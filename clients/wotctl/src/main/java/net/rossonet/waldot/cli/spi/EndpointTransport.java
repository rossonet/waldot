package net.rossonet.waldot.cli.spi;

import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.util.Locale;
import java.util.ServiceConfigurationError;
import java.util.ServiceLoader;
import java.util.StringJoiner;

/**
 * Transport of an endpoint with a scheme other than {@code opc.tcp}, provided
 * by a plugin with {@link ServiceLoader} (for example {@code ice://<rtu>} of
 * the logica distribution, a tunnel through the NATs).
 * <p>
 * Before the connection the command opens a {@link Channel}: a local
 * {@code opc.tcp} endpoint that forwards to the server. The client connects
 * to it and replaces the URL of the discovered endpoint with
 * {@link Channel#forceEndpointUrl()}, so the session goes through the channel
 * too. The channel is closed with the client (end of the command, or
 * {@code session_close} in the MCP server).
 */
public interface EndpointTransport {

	/** Open channel toward the server. */
	interface Channel extends AutoCloseable {

		/** Closes the channel (no exception). */
		@Override
		void close();

		/** Local OPC UA endpoint, e.g. {@code opc.tcp://127.0.0.1:41234/waldot}. */
		String endpoint();

		/**
		 * Value of the forced URL of the discovered endpoint, e.g.
		 * {@code 127.0.0.1:41234} (host and port of the local forward).
		 */
		String forceEndpointUrl();
	}

	/**
	 * Transport of the endpoint.
	 *
	 * @return null if the endpoint is {@code opc.tcp}, has no scheme or no
	 *         plugin handles its scheme
	 * @throws IllegalStateException if a transport cannot be loaded
	 */
	static EndpointTransport find(final String endpoint) {
		final String scheme = scheme(endpoint);
		if (scheme == null || scheme.startsWith("opc.")) {
			return null;
		}
		try {
			for (final EndpointTransport transport : ServiceLoader
					.load(EndpointTransport.class)) {
				if (scheme.equals(transport.scheme())) {
					return transport;
				}
			}
		} catch (final ServiceConfigurationError e) {
			throw new IllegalStateException(
					"trasporto per " + scheme + ":// non caricabile: "
							+ e.getMessage(),
					e);
		}
		return null;
	}

	/** Scheme of an endpoint in lower case, null if it has none. */
	static String scheme(final String endpoint) {
		if (endpoint == null) {
			return null;
		}
		final int end = endpoint.indexOf("://");
		return end > 0
				? endpoint.substring(0, end).trim().toLowerCase(Locale.ROOT)
				: null;
	}

	/**
	 * Opens the channel toward the server of the endpoint.
	 *
	 * @param endpoint endpoint with the scheme of this transport
	 * @param timeout  timeout of the connection given to the command (the
	 *                 transport may need more, e.g. ICE)
	 * @throws IOException              if the channel cannot be opened
	 * @throws IllegalArgumentException if the endpoint is not valid
	 */
	Channel open(URI endpoint, Duration timeout) throws IOException;

	/** Scheme handled, lower case without {@code ://}, e.g. {@code ice}. */
	String scheme();

	/**
	 * Example of an endpoint of this transport for the help of
	 * {@code --endpoint}, e.g. {@code ice://<rtu>}.
	 */
	default String example() {
		return scheme() + "://...";
	}

	/**
	 * Examples of the endpoints of the transports of the plugins, separated
	 * by commas; empty without transports (or if they cannot be loaded).
	 */
	static String examples() {
		final StringJoiner examples = new StringJoiner(", ");
		try {
			for (final EndpointTransport transport : ServiceLoader
					.load(EndpointTransport.class)) {
				examples.add(transport.example());
			}
		} catch (final ServiceConfigurationError e) {
			// reported when the endpoint is used
		}
		return examples.toString();
	}
}
