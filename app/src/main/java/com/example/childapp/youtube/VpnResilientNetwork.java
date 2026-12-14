package com.example.childapp.youtube;

import android.content.Context;

import androidx.annotation.NonNull;

import com.bumptech.glide.Glide;
import com.bumptech.glide.integration.okhttp3.OkHttpUrlLoader;
import com.bumptech.glide.load.model.GlideUrl;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

import okhttp3.Cookie;
import okhttp3.CookieJar;
import okhttp3.Dns;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

public final class VpnResilientNetwork {

    public static final String USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0";

    private static volatile OkHttpClient sharedClient;
    private static volatile boolean glideRegistered = false;

    private VpnResilientNetwork() {}

    public static void initGlide(@NonNull Context context) {
        if (!glideRegistered) {
            synchronized (VpnResilientNetwork.class) {
                if (!glideRegistered) {
                    try {
                        Glide.get(context.getApplicationContext())
                                .getRegistry()
                                .replace(GlideUrl.class, InputStream.class,
                                        new OkHttpUrlLoader.Factory(getSharedClient()));
                        glideRegistered = true;
                    } catch (Exception ignored) {}
                }
            }
        }
    }

    public static OkHttpClient getSharedClient() {
        if (sharedClient == null) {
            synchronized (VpnResilientNetwork.class) {
                if (sharedClient == null) {
                    sharedClient = new OkHttpClient.Builder()
                            .dns(new VpnResilientDns())
                            .cookieJar(new InMemoryCookieJar())
                            .retryOnConnectionFailure(true)
                            .connectTimeout(25, TimeUnit.SECONDS)
                            .readTimeout(35, TimeUnit.SECONDS)
                            .writeTimeout(35, TimeUnit.SECONDS)
                            .addInterceptor(chain -> {
                                Request orig = chain.request();
                                Request.Builder builder = orig.newBuilder();
                                if (orig.header("User-Agent") == null) {
                                    builder.header("User-Agent", USER_AGENT);
                                }
                                if (orig.header("Accept-Language") == null) {
                                    builder.header("Accept-Language", "en-US,en;q=0.9");
                                }
                                if (orig.header("Origin") == null) {
                                    builder.header("Origin", "https://www.youtube.com");
                                }
                                if (orig.header("Referer") == null) {
                                    builder.header("Referer", "https://www.youtube.com/");
                                }
                                return chain.proceed(builder.build());
                            })
                            .build();
                }
            }
        }
        return sharedClient;
    }

    public static final class InMemoryCookieJar implements CookieJar {
        private final Map<String, List<Cookie>> store = new ConcurrentHashMap<>();

        @Override
        public void saveFromResponse(@NonNull HttpUrl url, @NonNull List<Cookie> cookies) {
            if (cookies.isEmpty()) return;
            String host = url.host();
            List<Cookie> list = store.get(host);
            if (list == null) {
                list = new ArrayList<>();
                store.put(host, list);
            }
            synchronized (list) {
                for (Cookie c : cookies) {
                    for (int i = list.size() - 1; i >= 0; i--) {
                        if (list.get(i).name().equals(c.name())) {
                            list.remove(i);
                        }
                    }
                    list.add(c);
                }
            }
        }

        @NonNull
        @Override
        public List<Cookie> loadForRequest(@NonNull HttpUrl url) {
            List<Cookie> result = new ArrayList<>();
            String host = url.host();
            if (host.contains("youtube.com") || host.contains("google.com")) {
                HttpUrl ytBase = HttpUrl.parse("https://www.youtube.com");
                if (ytBase != null) {
                    Cookie c1 = Cookie.parse(ytBase, "CONSENT=YES+cb.20210328-17-p0.en+FX+667; Domain=.youtube.com; Path=/");
                    Cookie c2 = Cookie.parse(ytBase, "SOCS=CAI; Domain=.youtube.com; Path=/");
                    if (c1 != null) result.add(c1);
                    if (c2 != null) result.add(c2);
                }
            }
            for (Map.Entry<String, List<Cookie>> entry : store.entrySet()) {
                String domain = entry.getKey();
                if (host.equals(domain) || host.endsWith("." + domain)) {
                    List<Cookie> list = entry.getValue();
                    synchronized (list) {
                        result.addAll(list);
                    }
                }
            }
            return result;
        }
    }

    public static final class VpnResilientDns implements Dns {
        private static final class CacheEntry {
            final long expiresAt;
            final List<InetAddress> addresses;
            CacheEntry(long expiresAt, List<InetAddress> addresses) {
                this.expiresAt = expiresAt;
                this.addresses = addresses;
            }
        }

        private final Map<String, CacheEntry> cache = new ConcurrentHashMap<>();
        private final OkHttpClient dohClient = new OkHttpClient.Builder()
                .connectTimeout(8, TimeUnit.SECONDS)
                .readTimeout(8, TimeUnit.SECONDS)
                .build();

        @NonNull
        @Override
        public List<InetAddress> lookup(@NonNull String hostname) throws UnknownHostException {
            long now = System.currentTimeMillis();
            CacheEntry cached = cache.get(hostname);
            if (cached != null && now < cached.expiresAt && !cached.addresses.isEmpty()) {
                return cached.addresses;
            }

            try {
                List<InetAddress> sys = new ArrayList<>(Dns.SYSTEM.lookup(hostname));
                if (!sys.isEmpty()) {
                    Collections.sort(sys, (a, b) -> {
                        int aScore = (a instanceof Inet4Address) ? 0 : 1;
                        int bScore = (b instanceof Inet4Address) ? 0 : 1;
                        return Integer.compare(aScore, bScore);
                    });
                    cache.put(hostname, new CacheEntry(now + 10 * 60 * 1000L, sys));
                    return sys;
                }
            } catch (Exception ignored) {}

            String[] dohEndpoints = new String[]{
                    "https://1.1.1.1/dns-query?name=" + hostname + "&type=A",
                    "https://8.8.8.8/dns-query?name=" + hostname + "&type=A"
            };
            for (String endpoint : dohEndpoints) {
                try {
                    Request req = new Request.Builder()
                            .url(endpoint)
                            .header("Accept", "application/dns-json")
                            .build();
                    try (Response res = dohClient.newCall(req).execute()) {
                        if (res.isSuccessful() && res.body() != null) {
                            String bodyStr = res.body().string();
                            JSONObject json = new JSONObject(bodyStr);
                            JSONArray answers = json.optJSONArray("Answer");
                            List<InetAddress> ips = new ArrayList<>();
                            if (answers != null) {
                                for (int i = 0; i < answers.length(); i++) {
                                    JSONObject item = answers.optJSONObject(i);
                                    if (item != null && item.optInt("type") == 1) {
                                        String ipStr = item.optString("data", "").trim();
                                        if (!ipStr.isEmpty()) {
                                            ips.add(InetAddress.getByName(ipStr));
                                        }
                                    }
                                }
                            }
                            if (!ips.isEmpty()) {
                                cache.put(hostname, new CacheEntry(now + 10 * 60 * 1000L, ips));
                                return ips;
                            }
                        }
                    }
                } catch (Exception ignored) {}
            }

            throw new UnknownHostException("Unable to resolve host " + hostname);
        }
    }
}
