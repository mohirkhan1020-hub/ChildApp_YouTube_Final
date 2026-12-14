package com.example.childapp.youtube;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.text.TextUtils;

import androidx.annotation.NonNull;

import org.schabi.newpipe.extractor.NewPipe;
import org.schabi.newpipe.extractor.ServiceList;
import org.schabi.newpipe.extractor.StreamingService;
import org.schabi.newpipe.extractor.UrlIdHandler;
import org.schabi.newpipe.extractor.exceptions.ExtractionException;
import org.schabi.newpipe.extractor.linkhandler.LinkHandlerFactory;
import org.schabi.newpipe.extractor.linkhandler.ListLinkHandler;
import org.schabi.newpipe.extractor.linkhandler.ListLinkHandlerFactory;
import org.schabi.newpipe.extractor.linkhandler.SearchQueryHandler;
import org.schabi.newpipe.extractor.linkhandler.SearchQueryHandlerFactory;
import org.schabi.newpipe.extractor.stream.AudioStream;
import org.schabi.newpipe.extractor.stream.Description;
import org.schabi.newpipe.extractor.stream.StreamInfo;
import org.schabi.newpipe.extractor.stream.StreamInfoItem;
import org.schabi.newpipe.extractor.stream.VideoStream;

import java.io.IOException;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;

import okhttp3.Cache;
import okhttp3.Dns;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

public final class YouTubeBackend {

    private static volatile boolean initialized = false;
    private static volatile OkHttpClient sharedClient;

    private YouTubeBackend() {}

    public static synchronized OkHttpClient getHttpClient(@NonNull Context context) {
        if (sharedClient != null) return sharedClient;
        Context appCtx = context.getApplicationContext();

        Dns resilientDns = hostname -> {
            try {
                return Dns.SYSTEM.lookup(hostname);
            } catch (UnknownHostException primaryEx) {
                try {
                    return Arrays.asList(InetAddress.getAllByName(hostname));
                } catch (Throwable secondaryEx) {
                    if ("www.youtube.com".equalsIgnoreCase(hostname)
                            || "m.youtube.com".equalsIgnoreCase(hostname)
                            || "youtubei.googleapis.com".equalsIgnoreCase(hostname)) {
                        return Collections.singletonList(InetAddress.getByName("142.250.190.78"));
                    }
                    throw primaryEx;
                }
            }
        };

        OkHttpClient.Builder builder = new OkHttpClient.Builder()
                .dns(resilientDns)
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .writeTimeout(15, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true);

        try {
            java.io.File cacheDir = new java.io.File(appCtx.getCacheDir(), "yt_okhttp_cache");
            if (!cacheDir.exists()) cacheDir.mkdirs();
            builder.cache(new Cache(cacheDir, 25L * 1024L * 1024L));
        } catch (Throwable ignored) {}

        sharedClient = builder.build();
        return sharedClient;
    }

    public static synchronized void ensureInitialized(@NonNull Context context) {
        if (initialized) return;
        final OkHttpClient client = getHttpClient(context);
        NewPipe.init(new org.schabi.newpipe.extractor.downloader.Downloader() {
            @Override
            public org.schabi.newpipe.extractor.downloader.Response execute(
                    org.schabi.newpipe.extractor.downloader.Request request)
                    throws IOException, org.schabi.newpipe.extractor.exceptions.ReCaptchaException {
                Request.Builder reqBuilder = new Request.Builder().url(request.url());
                for (java.util.Map.Entry<String, List<String>> entry : request.headers().entrySet()) {
                    String name = entry.getKey();
                    if (name == null || entry.getValue() == null) continue;
                    for (String val : entry.getValue()) {
                        reqBuilder.addHeader(name, val);
                    }
                }
                if (request.dataToSend() != null) {
                    reqBuilder.method(request.httpMethod(),
                            okhttp3.RequestBody.create(request.dataToSend()));
                } else {
                    reqBuilder.method(request.httpMethod(), null);
                }

                try (Response resp = client.newCall(reqBuilder.build()).execute()) {
                    byte[] bodyBytes = resp.body() != null ? resp.body().bytes() : new byte[0];
                    java.util.Map<String, List<String>> respHeaders = new java.util.HashMap<>();
                    for (String hName : resp.headers().names()) {
                        respHeaders.put(hName, resp.headers(hName));
                    }
                    return new org.schabi.newpipe.extractor.downloader.Response(
                            resp.code(),
                            resp.message(),
                            respHeaders,
                            bodyBytes,
                            resp.request().url().toString()
                    );
                }
            }
        });
        initialized = true;
    }

    public static boolean isVpnActive(@NonNull Context context) {
        ConnectivityManager cm = (ConnectivityManager) context.getApplicationContext()
                .getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) return false;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Network net = cm.getActiveNetwork();
            if (net == null) return false;
            NetworkCapabilities caps = cm.getNetworkCapabilities(net);
            return caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN);
        }
        return false;
    }

    public static String extractDescription(@NonNull StreamInfo info) {
        Description desc = info.getDescription();
        if (desc == null) return "";
        String content = desc.getContent();
        return content != null ? content : "";
    }

    public static StreamInfo getStreamInfo(@NonNull Context context, @NonNull String videoUrl)
            throws IOException, ExtractionException {
        ensureInitialized(context);
        StreamingService yt = ServiceList.YouTube;
        return StreamInfo.getInfo(yt, videoUrl);
    }

    public static List<StreamInfoItem> searchVideos(@NonNull Context context, @NonNull String query)
            throws IOException, ExtractionException {
        ensureInitialized(context);
        StreamingService yt = ServiceList.YouTube;
        SearchQueryHandlerFactory sf = yt.getSearchQHFactory();
        SearchQueryHandler sqh = sf.fromQuery(query);
        org.schabi.newpipe.extractor.search.SearchExtractor extractor = yt.getSearchExtractor(sqh);
        extractor.fetchPage();
        List<StreamInfoItem> out = new ArrayList<>();
        for (org.schabi.newpipe.extractor.InfoItem item : extractor.getInitialPage().getItems()) {
            if (item instanceof StreamInfoItem) {
                out.add((StreamInfoItem) item);
            }
        }
        return out;
    }

    public static List<StreamInfoItem> getTrendingFeed(@NonNull Context context)
            throws IOException, ExtractionException {
        ensureInitialized(context);
        StreamingService yt = ServiceList.YouTube;
        ListLinkHandlerFactory kf = yt.getKioskList().getDefaultKioskExtractor(null).getLinkHandlerFactory();
        ListLinkHandler lh = kf.fromUrl("https://www.youtube.com/feed/trending");
        org.schabi.newpipe.extractor.kiosk.KioskExtractor<?> extractor = yt.getKioskList().getExtractorById("Trending", lh);
        extractor.fetchPage();
        List<StreamInfoItem> out = new ArrayList<>();
        for (org.schabi.newpipe.extractor.InfoItem item : extractor.getInitialPage().getItems()) {
            if (item instanceof StreamInfoItem) {
                out.add((StreamInfoItem) item);
            }
        }
        return out;
    }

    public static String pickBestVideoUrl(@NonNull StreamInfo info) {
        List<VideoStream> streams = info.getVideoStreams();
        if (streams != null) {
            for (VideoStream vs : streams) {
                if (!TextUtils.isEmpty(vs.getContent()) && vs.isVideoOnly() == false) {
                    return vs.getContent();
                }
            }
            if (!streams.isEmpty() && !TextUtils.isEmpty(streams.get(0).getContent())) {
                return streams.get(0).getContent();
            }
        }
        if (!TextUtils.isEmpty(info.getUrl())) {
            return info.getUrl();
        }
        return "";
    }

    public static String pickBestAudioUrl(@NonNull StreamInfo info) {
        List<AudioStream> streams = info.getAudioStreams();
        if (streams != null) {
            for (AudioStream as : streams) {
                if (!TextUtils.isEmpty(as.getContent())) {
                    return as.getContent();
                }
            }
        }
        return pickBestVideoUrl(info);
    }

    public static String friendlyErrorMessage(@NonNull Context context, @NonNull Throwable t) {
        String raw = t.getMessage() != null ? t.getMessage() : t.getClass().getSimpleName();
        if (isVpnActive(context)) {
            return "VPN active: stream/DNS issue (" + raw + "). Try switching VPN server or disabling VPN for YouTube.";
        }
        return "Network/Extractor error: " + raw;
    }
}
