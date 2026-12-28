package cn.syo.domain.common;

import cn.syo.types.exception.AppException;
import com.openai.core.RequestOptions;
import com.openai.core.Timeout;
import com.openai.core.http.Headers;
import com.openai.core.http.HttpClient;
import com.openai.core.http.HttpMethod;
import com.openai.core.http.HttpRequest;
import com.openai.core.http.HttpRequestBody;
import com.openai.core.http.HttpResponse;
import com.openai.errors.OpenAIIoException;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.BufferedSink;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.Proxy;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * 面向 OpenAI Java SDK 的安全 HTTP 客户端：
 * 1. 禁止所有 HTTP/HTTPS 重定向（followRedirects=false, followSslRedirects=false）；
 * 2. 请求发起前校验 URL，且在 OkHttp 连接期通过自定义 Dns 校验解析后的真实 IP（防 DNS 重绑定）；
 * 3. 收到 3xx 响应直接按策略拒绝，不跟随跳转。
 */
public final class SafeOpenAiHttpClient implements HttpClient {

    private final OkHttpClient okHttpClient;
    private final ModelUrlPolicy urlPolicy;

    public SafeOpenAiHttpClient(ModelUrlPolicy urlPolicy, Duration timeout) {
        this.urlPolicy = Objects.requireNonNull(urlPolicy, "urlPolicy 不能为 null");
        Duration effectiveTimeout = timeout == null ? Duration.ofMinutes(2) : timeout;
        OkHttpClient.Builder clientBuilder = new OkHttpClient.Builder()
                .followRedirects(false)
                .followSslRedirects(false)
                .dns(urlPolicy::resolveAndValidateForConnect)
                .connectTimeout(Duration.ofSeconds(15))
                .readTimeout(effectiveTimeout)
                .writeTimeout(effectiveTimeout)
                .callTimeout(Duration.ZERO);
        if (!urlPolicy.isAllowSystemProxy()) {
            clientBuilder.proxy(Proxy.NO_PROXY);
        }
        this.okHttpClient = clientBuilder.build();
    }

    @Override
    public HttpResponse execute(HttpRequest request, RequestOptions requestOptions) {
        try {
            urlPolicy.validateRequestUrl(request.url());
            Call call = newCall(request, requestOptions);
            Response response = call.execute();
            return toSafeHttpResponse(response);
        } catch (AppException e) {
            throw e;
        } catch (ModelUrlPolicy.DisallowedHostException e) {
            throw e.policyException();
        } catch (IOException e) {
            throw new OpenAIIoException("Request failed", e);
        } finally {
            closeRequestBody(request);
        }
    }

    @Override
    public CompletableFuture<HttpResponse> executeAsync(HttpRequest request, RequestOptions requestOptions) {
        CompletableFuture<HttpResponse> future = new CompletableFuture<>();
        try {
            urlPolicy.validateRequestUrl(request.url());
        } catch (AppException e) {
            closeRequestBody(request);
            future.completeExceptionally(e);
            return future;
        }

        Call call = newCall(request, requestOptions);
        call.enqueue(new Callback() {
            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) {
                try {
                    future.complete(toSafeHttpResponse(response));
                } catch (AppException e) {
                    future.completeExceptionally(e);
                } catch (Throwable t) {
                    response.close();
                    future.completeExceptionally(t);
                }
            }

            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                if (e instanceof ModelUrlPolicy.DisallowedHostException disallowed) {
                    future.completeExceptionally(disallowed.policyException());
                } else {
                    future.completeExceptionally(new OpenAIIoException("Request failed", e));
                }
            }
        });
        future.whenComplete((res, err) -> {
            if (future.isCancelled()) {
                call.cancel();
            }
            closeRequestBody(request);
        });
        return future;
    }

    @Override
    public void close() {
        okHttpClient.dispatcher().executorService().shutdown();
        okHttpClient.connectionPool().evictAll();
    }

    private Call newCall(HttpRequest request, RequestOptions requestOptions) {
        OkHttpClient client = applyTimeout(requestOptions);
        Request.Builder builder = new Request.Builder().url(request.url());

        Headers headers = request.headers();
        for (String name : headers.names()) {
            for (String value : headers.values(name)) {
                builder.addHeader(name, value);
            }
        }

        RequestBody body = toOkHttpBody(request.method(), request.body());
        builder.method(request.method().name(), body);
        return client.newCall(builder.build());
    }

    private OkHttpClient applyTimeout(RequestOptions requestOptions) {
        if (requestOptions == null || requestOptions.getTimeout() == null) {
            return okHttpClient;
        }
        Timeout timeout = requestOptions.getTimeout();
        return okHttpClient.newBuilder()
                .connectTimeout(timeout.connect().toMillis(), TimeUnit.MILLISECONDS)
                .readTimeout(timeout.read().toMillis(), TimeUnit.MILLISECONDS)
                .writeTimeout(timeout.write().toMillis(), TimeUnit.MILLISECONDS)
                .callTimeout(timeout.request().toMillis(), TimeUnit.MILLISECONDS)
                .build();
    }

    private static @Nullable RequestBody toOkHttpBody(HttpMethod method, @Nullable HttpRequestBody body) {
        if (body == null) {
            if (method == HttpMethod.POST || method == HttpMethod.PUT || method == HttpMethod.PATCH) {
                return RequestBody.create(new byte[0]);
            }
            return null;
        }
        MediaType mediaType = body.contentType() != null ? MediaType.parse(body.contentType()) : null;
        return new RequestBody() {
            @Override
            public @Nullable MediaType contentType() {
                return mediaType;
            }

            @Override
            public long contentLength() {
                return body.contentLength();
            }

            @Override
            public void writeTo(@NonNull BufferedSink sink) {
                body.writeTo(sink.outputStream());
            }

            @Override
            public boolean isOneShot() {
                return !body.repeatable();
            }
        };
    }

    private static HttpResponse toSafeHttpResponse(Response response) {
        int code = response.code();
        if (code >= 300 && code < 400) {
            response.close();
            ModelUrlPolicy.rejectRedirect(code);
        }

        Headers.Builder headersBuilder = Headers.builder();
        for (Map.Entry<String, List<String>> entry : response.headers().toMultimap().entrySet()) {
            headersBuilder.put(entry.getKey(), entry.getValue());
        }
        Headers headers = headersBuilder.build();
        ResponseBody responseBody = response.body();
        InputStream stream = responseBody != null ? responseBody.byteStream() : new ByteArrayInputStream(new byte[0]);

        return new HttpResponse() {
            @Override
            public int statusCode() {
                return code;
            }

            @Override
            public Headers headers() {
                return headers;
            }

            @Override
            public InputStream body() {
                return stream;
            }

            @Override
            public void close() {
                response.close();
            }
        };
    }

    private static void closeRequestBody(HttpRequest request) {
        HttpRequestBody body = request.body();
        if (body != null) {
            body.close();
        }
    }
}
