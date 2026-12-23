package net.rossonet.waldot.cli.spi;

import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Transport of the scheme {@code fake://} for the tests: a channel on
 * {@code opc.tcp://127.0.0.1:4999} without network; {@code fake://fail}
 * fails.
 */
public final class FakeEndpointTransport implements EndpointTransport {

	/** Channel opened by the transport. */
	public record Opened(URI uri, Duration timeout, AtomicBoolean closed)
			implements Channel {

		@Override
		public void close() {
			closed.set(true);
		}

		@Override
		public String endpoint() {
			return "opc.tcp://127.0.0.1:4999" + uri.getPath();
		}

		@Override
		public String forceEndpointUrl() {
			return "127.0.0.1:4999";
		}
	}

	/** Channels opened since the last {@link #reset()}. */
	public static final List<Opened> OPENED = new ArrayList<>();

	public static synchronized void reset() {
		OPENED.clear();
	}

	@Override
	public Channel open(final URI endpoint, final Duration timeout)
			throws IOException {
		if ("fail".equals(endpoint.getHost())) {
			throw new IOException("rtu non raggiungibile");
		}
		final Opened opened = new Opened(endpoint, timeout, new AtomicBoolean());
		synchronized (FakeEndpointTransport.class) {
			OPENED.add(opened);
		}
		return opened;
	}

	@Override
	public String example() {
		return "fake://<nome>";
	}

	@Override
	public String scheme() {
		return "fake";
	}
}
