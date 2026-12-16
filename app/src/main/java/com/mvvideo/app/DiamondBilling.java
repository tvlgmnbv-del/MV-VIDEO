package com.mvvideo.app;

import android.app.Activity;

import com.android.billingclient.api.AcknowledgePurchaseParams;
import com.android.billingclient.api.BillingClient;
import com.android.billingclient.api.BillingClientStateListener;
import com.android.billingclient.api.BillingFlowParams;
import com.android.billingclient.api.BillingResult;
import com.android.billingclient.api.ConsumeParams;
import com.android.billingclient.api.PendingPurchasesParams;
import com.android.billingclient.api.ProductDetails;
import com.android.billingclient.api.Purchase;
import com.android.billingclient.api.PurchasesUpdatedListener;
import com.android.billingclient.api.QueryProductDetailsParams;
import com.android.billingclient.api.QueryPurchasesParams;

import java.util.ArrayList;
import java.util.List;

/**
 * Via Láxia 0.47.6 — Google Play Billing (compra de diamantes).
 *
 * Fluxo (igual Kwai/TikTok): abre a tela de diamantes → o Play mostra
 * os pacotes com o preço oficial → o usuário paga pelo Google Play →
 * a compra volta aqui → o comprovante (purchaseToken) vai para o
 * servidor (DiamondStore.verifyPurchase) → SÓ o servidor credita.
 * Este arquivo NUNCA soma saldo: ele só vende e entrega o comprovante.
 *
 * Se os produtos ainda não existirem no Play Console, a lista vem
 * vazia e a tela explica os IDs para criar — nenhum dinheiro é cobrado.
 */
final class DiamondBilling {

    interface ProductsCallback {
        void onResult(List<ProductDetails> products);
        void onError(String message);
    }

    interface PurchaseCallback {
        /** Compra paga no Play: falta validar no servidor e creditar. */
        void onPurchased(String productId, String purchaseToken);
        void onError(String message);
        void onPending(String message);
    }

    private final Activity activity;
    private BillingClient client;
    private PurchaseCallback purchaseCallback;
    private boolean connected;

    DiamondBilling(Activity activity) {
        this.activity = activity;
    }

    /** Liga no Play e, ao conectar, devolve compras pagas ainda não confirmadas. */
    void start(PurchaseCallback callback) {
        this.purchaseCallback = callback;
        if (client != null && connected) {
            resumePendingPurchases();
            return;
        }
        PurchasesUpdatedListener listener = (billingResult, purchases) -> {
            if (billingResult.getResponseCode() == BillingClient.BillingResponseCode.OK
                    && purchases != null) {
                for (Purchase purchase : purchases) handlePurchase(purchase);
            } else if (billingResult.getResponseCode()
                    == BillingClient.BillingResponseCode.USER_CANCELED) {
                if (purchaseCallback != null) purchaseCallback.onError("Compra cancelada.");
            } else if (billingResult.getResponseCode()
                    != BillingClient.BillingResponseCode.OK) {
                if (purchaseCallback != null) purchaseCallback.onError(
                        "O Google Play não completou a compra. Tente de novo.");
            }
        };
        client = BillingClient.newBuilder(activity)
                .setListener(listener)
                .enablePendingPurchases(
                        PendingPurchasesParams.newBuilder()
                                .enableOneTimeProducts().build())
                .build();
        client.startConnection(new BillingClientStateListener() {
            @Override
            public void onBillingSetupFinished(BillingResult billingResult) {
                connected = billingResult.getResponseCode()
                        == BillingClient.BillingResponseCode.OK;
                if (connected) resumePendingPurchases();
            }

            @Override
            public void onBillingServiceDisconnected() {
                connected = false;
            }
        });
    }

    /** Busca os pacotes no Play Console (preço oficial vem daqui). */
    void queryProducts(ProductsCallback callback) {
        if (client == null || !connected) {
            callback.onError("Ainda ligando no Google Play. Tente de novo em instantes.");
            return;
        }
        List<QueryProductDetailsParams.Product> products = new ArrayList<>();
        for (String id : DiamondStore.PRODUCT_IDS) {
            products.add(QueryProductDetailsParams.Product.newBuilder()
                    .setProductId(id)
                    .setProductType(BillingClient.ProductType.INAPP)
                    .build());
        }
        QueryProductDetailsParams params = QueryProductDetailsParams.newBuilder()
                .setProductList(products).build();
        client.queryProductDetailsAsync(params, (billingResult, productDetailsList) -> {
            if (billingResult.getResponseCode() != BillingClient.BillingResponseCode.OK) {
                callback.onError("O Google Play não devolveu os pacotes agora.");
                return;
            }
            callback.onResult(productDetailsList);
        });
    }

    /** Abre a tela de pagamento do Google Play para um pacote. */
    void buy(ProductDetails details) {
        if (client == null || !connected) return;
        BillingFlowParams.ProductDetailsParams productParams =
                BillingFlowParams.ProductDetailsParams.newBuilder()
                        .setProductDetails(details).build();
        List<BillingFlowParams.ProductDetailsParams> list = new ArrayList<>();
        list.add(productParams);
        BillingFlowParams params = BillingFlowParams.newBuilder()
                .setProductDetailsParamsList(list).build();
        client.launchBillingFlow(activity, params);
    }

    /** Devolve compras pagas que ainda não foram confirmadas/creditadas. */
    void resumePendingPurchases() {
        if (client == null || !connected) return;
        QueryPurchasesParams params = QueryPurchasesParams.newBuilder()
                .setProductType(BillingClient.ProductType.INAPP).build();
        client.queryPurchasesAsync(params, (billingResult, purchases) -> {
            if (billingResult.getResponseCode() != BillingClient.BillingResponseCode.OK
                    || purchases == null) return;
            for (Purchase purchase : purchases) handlePurchase(purchase);
        });
    }

    private void handlePurchase(Purchase purchase) {
        if (purchase == null || purchaseCallback == null) return;
        if (purchase.getPurchaseState() != Purchase.PurchaseState.PURCHASED) {
            if (purchase.getPurchaseState() == Purchase.PurchaseState.PENDING) {
                purchaseCallback.onPending(
                        "Pagamento em análise pelo Google Play. Assim que confirmar, "
                                + "seus diamantes entram na conta.");
            }
            return;
        }
        List<String> products = purchase.getProducts();
        if (products == null || products.isEmpty()) return;
        String productId = products.get(0);
        if (DiamondStore.amountForProduct(productId) <= 0) return;
        // Consumível: só consome DEPOIS que o servidor creditar, para o
        // usuário poder comprar o mesmo pacote de novo. Quem consome é a
        // tela, após verifyPurchase devolver "credited".
        purchaseCallback.onPurchased(productId, purchase.getPurchaseToken());
    }

    /** Libera o pacote para comprar de novo (só depois do crédito no servidor). */
    void consume(String purchaseToken, Runnable onDone) {
        if (client == null || !connected || purchaseToken == null) {
            if (onDone != null) onDone.run();
            return;
        }
        ConsumeParams params = ConsumeParams.newBuilder()
                .setPurchaseToken(purchaseToken).build();
        client.consumeAsync(params, (billingResult, token) -> {
            if (onDone != null) onDone.run();
        });
    }

    /** Confirma a compra no Play sem consumir (não usado para consumíveis). */
    void acknowledge(String purchaseToken) {
        if (client == null || !connected || purchaseToken == null) return;
        AcknowledgePurchaseParams params = AcknowledgePurchaseParams.newBuilder()
                .setPurchaseToken(purchaseToken).build();
        client.acknowledgePurchaseAsync(params, billingResult -> {
        });
    }

    void end() {
        try {
            if (client != null) client.endConnection();
        } catch (Exception ignored) {
        }
        client = null;
        connected = false;
    }
}
