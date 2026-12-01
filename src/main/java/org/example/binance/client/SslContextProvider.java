package org.example.binance.client;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLEngine;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509ExtendedTrustManager;
import javax.net.ssl.X509TrustManager;
import java.net.Socket;
import java.security.KeyStore;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Builds an {@link SSLContext} that validates TLS certificates against the default JVM
 * {@code cacerts} truststore and, on Windows, also the native {@code Windows-ROOT} certificate store.
 */
public final class SslContextProvider {

    private SslContextProvider() {
    }

    public static SSLContext createSystemAwareSslContext() {
        try {
            List<X509TrustManager> managers = new ArrayList<>();
            addTrustManagers(managers, null);

            String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
            if (os.contains("win")) {
                try {
                    KeyStore windowsRoot = KeyStore.getInstance("Windows-ROOT");
                    windowsRoot.load(null, null);
                    addTrustManagers(managers, windowsRoot);
                } catch (Exception ignored) {
                    // Fall back to default JVM truststore if Windows-ROOT is unavailable
                }
            }

            if (managers.isEmpty()) {
                return SSLContext.getDefault();
            }

            SSLContext context = SSLContext.getInstance("TLS");
            context.init(null, new TrustManager[]{new CompositeX509TrustManager(managers)}, null);
            return context;
        } catch (Exception e) {
            throw new IllegalStateException("Failed to initialize SSLContext", e);
        }
    }

    private static void addTrustManagers(List<X509TrustManager> target, KeyStore keyStore) throws Exception {
        TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        tmf.init(keyStore);
        for (TrustManager tm : tmf.getTrustManagers()) {
            if (tm instanceof X509TrustManager x509) {
                target.add(x509);
            }
        }
    }

    private static final class CompositeX509TrustManager extends X509ExtendedTrustManager {
        private final List<X509TrustManager> delegates;
        private final X509Certificate[] acceptedIssuers;

        private CompositeX509TrustManager(List<X509TrustManager> delegates) {
            this.delegates = List.copyOf(delegates);
            this.acceptedIssuers = delegates.stream()
                    .flatMap(tm -> Arrays.stream(tm.getAcceptedIssuers()))
                    .toArray(X509Certificate[]::new);
        }

        @Override
        public void checkClientTrusted(X509Certificate[] chain, String authType) throws CertificateException {
            checkWithDelegates(tm -> tm.checkClientTrusted(chain, authType));
        }

        @Override
        public void checkServerTrusted(X509Certificate[] chain, String authType) throws CertificateException {
            checkWithDelegates(tm -> tm.checkServerTrusted(chain, authType));
        }

        @Override
        public void checkClientTrusted(X509Certificate[] chain, String authType, Socket socket) throws CertificateException {
            checkWithDelegates(tm -> {
                if (tm instanceof X509ExtendedTrustManager ext) {
                    ext.checkClientTrusted(chain, authType, socket);
                } else {
                    tm.checkClientTrusted(chain, authType);
                }
            });
        }

        @Override
        public void checkServerTrusted(X509Certificate[] chain, String authType, Socket socket) throws CertificateException {
            checkWithDelegates(tm -> {
                if (tm instanceof X509ExtendedTrustManager ext) {
                    ext.checkServerTrusted(chain, authType, socket);
                } else {
                    tm.checkServerTrusted(chain, authType);
                }
            });
        }

        @Override
        public void checkClientTrusted(X509Certificate[] chain, String authType, SSLEngine engine) throws CertificateException {
            checkWithDelegates(tm -> {
                if (tm instanceof X509ExtendedTrustManager ext) {
                    ext.checkClientTrusted(chain, authType, engine);
                } else {
                    tm.checkClientTrusted(chain, authType);
                }
            });
        }

        @Override
        public void checkServerTrusted(X509Certificate[] chain, String authType, SSLEngine engine) throws CertificateException {
            checkWithDelegates(tm -> {
                if (tm instanceof X509ExtendedTrustManager ext) {
                    ext.checkServerTrusted(chain, authType, engine);
                } else {
                    tm.checkServerTrusted(chain, authType);
                }
            });
        }

        @Override
        public X509Certificate[] getAcceptedIssuers() {
            return acceptedIssuers.clone();
        }

        private void checkWithDelegates(TrustCheck check) throws CertificateException {
            CertificateException lastError = null;
            for (X509TrustManager tm : delegates) {
                try {
                    check.verify(tm);
                    return;
                } catch (CertificateException ex) {
                    lastError = ex;
                }
            }
            if (lastError != null) {
                throw lastError;
            }
            throw new CertificateException("No X509TrustManager delegates configured");
        }

        @FunctionalInterface
        private interface TrustCheck {
            void verify(X509TrustManager tm) throws CertificateException;
        }
    }
}
