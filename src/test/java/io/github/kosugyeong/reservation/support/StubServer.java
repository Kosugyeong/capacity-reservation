package io.github.kosugyeong.reservation.support;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import com.sun.net.httpserver.HttpServer;

/**
 * 테스트용 진짜 HTTP 서버(JDK 내장). 응답 지연 · 상태 코드를 바꿔 외부 서비스 장애를 흉내 낸다.
 * Docker 없이 실제 네트워크 타임아웃까지 검증할 수 있다.
 */
public final class StubServer implements AutoCloseable {

	private final HttpServer server;

	private final AtomicInteger hits = new AtomicInteger();

	private volatile Duration delay = Duration.ZERO;

	private volatile int status = 200;

	private volatile String body = "{}";

	private StubServer(HttpServer server) {
		this.server = server;
	}

	public static StubServer start() throws IOException {
		HttpServer http = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		StubServer stub = new StubServer(http);
		http.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
		http.createContext("/", exchange -> {
			stub.hits.incrementAndGet();
			try {
				Thread.sleep(stub.delay);
			}
			catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
			byte[] bytes = stub.body.getBytes(StandardCharsets.UTF_8);
			exchange.getResponseHeaders().add("Content-Type", "application/json");
			try {
				exchange.sendResponseHeaders(stub.status, bytes.length);
				try (OutputStream out = exchange.getResponseBody()) {
					out.write(bytes);
				}
			}
			catch (IOException clientGone) {
				// 클라이언트가 타임아웃으로 먼저 끊은 경우
			}
			finally {
				exchange.close();
			}
		});
		http.start();
		return stub;
	}

	public String baseUrl() {
		return "http://127.0.0.1:" + server.getAddress().getPort();
	}

	public StubServer respond(int status, String body) {
		this.status = status;
		this.body = body;
		return this;
	}

	public StubServer delay(Duration delay) {
		this.delay = delay;
		return this;
	}

	public int hits() {
		return hits.get();
	}

	@Override
	public void close() {
		server.stop(0);
	}

}
