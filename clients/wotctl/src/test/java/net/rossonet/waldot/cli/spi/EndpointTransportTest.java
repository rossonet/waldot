package net.rossonet.waldot.cli.spi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import net.rossonet.waldot.cli.CliTestSupport.Result;
import net.rossonet.waldot.cli.CommandTestBase;
import net.rossonet.waldot.cli.support.ExitCodes;
import net.rossonet.waldot.client.api.WaldOTAgentClientConfiguration;

/**
 * Endpoints with the scheme of a transport of a plugin: the command opens
 * the channel, connects to its local endpoint with the forced URL and closes
 * it at the end.
 */
class EndpointTransportTest extends CommandTestBase {

	@BeforeEach
	void resetTransport() {
		FakeEndpointTransport.reset();
	}

	@Test
	void examplesInTheHelpOfEndpoint() {
		assertEquals("fake://<nome>", EndpointTransport.examples());
		final Result help = run("about", "--help");
		assertEquals(0, help.exitCode(), help.err());
		assertTrue(help.out().replaceAll("\\s+", " ")
				.contains("Anche gli endpoint dei plugin: fake://<nome>."),
				help.out());
	}

	@Test
	void find() {
		assertNull(EndpointTransport.find("opc.tcp://localhost:12686/waldot"));
		assertNull(EndpointTransport.find("localhost:12686"));
		assertNull(EndpointTransport.find("sconosciuto://rtu-1"));
		assertInstanceOf(FakeEndpointTransport.class,
				EndpointTransport.find("FAKE://rtu-1"));
		assertEquals("fake", EndpointTransport.scheme("Fake://x"));
		assertNull(EndpointTransport.scheme(null));
	}

	@Test
	void commandThroughTheChannel() {
		final Result result = run("about", "--endpoint", "fake://rtu-1/waldot",
				"--connect-timeout", "7s");
		assertEquals(0, result.exitCode(), result.err());
		final WaldOTAgentClientConfiguration configuration = mock.configuration;
		assertEquals("opc.tcp://127.0.0.1:4999/waldot",
				configuration.getBaseWaldOTOpcEndpoint());
		assertEquals("127.0.0.1:4999",
				configuration.getForceDiscoveredEndpointUrl());
		assertEquals(1, FakeEndpointTransport.OPENED.size());
		final FakeEndpointTransport.Opened opened = FakeEndpointTransport.OPENED
				.get(0);
		assertEquals(URI.create("fake://rtu-1/waldot"), opened.uri());
		assertEquals(7, opened.timeout().toSeconds());
		assertTrue(opened.closed().get(), "channel closed after the command");
	}

	@Test
	void channelWinsOverForcedUrl() {
		final Result result = run("about", "--endpoint", "fake://rtu-1/waldot",
				"--force-endpoint-url", "altro-host");
		assertEquals(0, result.exitCode(), result.err());
		assertEquals("127.0.0.1:4999",
				mock.configuration.getForceDiscoveredEndpointUrl());
	}

	@Test
	void channelNotOpened() {
		final Result result = run("about", "--endpoint", "fake://fail/waldot");
		assertEquals(ExitCodes.CONNECTION, result.exitCode(), result.err());
		assertTrue(result.err().contains(
				"canale verso fake://fail/waldot non aperto: rtu non raggiungibile"),
				result.err());
		assertNull(mock.configuration, "no client without the channel");
	}
}
