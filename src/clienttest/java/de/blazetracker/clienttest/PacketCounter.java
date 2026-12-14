package de.blazetracker.clienttest;

import java.util.concurrent.atomic.AtomicInteger;

/** Nur Client-Test: Chat-Nachrichten und Befehle vom Client an den Server (die Mod darf keine senden). */
public final class PacketCounter {
	public static final AtomicInteger CHAT_PACKETS = new AtomicInteger();

	private PacketCounter() {}
}
