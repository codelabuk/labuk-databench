package org.codelabuk.databench.workload

import java.time.Duration

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class QuantitiesTest:

  @Test def durations(): Unit =
    assertEquals(Right(Duration.ofMillis(500)), Quantities.duration("500ms"))
    assertEquals(Right(Duration.ofSeconds(30)), Quantities.duration("30s"))
    assertEquals(Right(Duration.ofMillis(1500)), Quantities.duration("1.5s"))
    assertEquals(Right(Duration.ofSeconds(90)), Quantities.duration("1m30s"))
    assertEquals(Right(Duration.ofHours(1)), Quantities.duration("1h"))
    assertEquals(Right(Duration.ofSeconds(45)), Quantities.duration("45"))
    assertTrue(Quantities.duration("10 minutes").isLeft)
    assertTrue(Quantities.duration("").isLeft)
    assertTrue(Quantities.duration("5x").left.toOption.get.contains("expected a duration"))

  @Test def rates(): Unit =
    assertEquals(Right(200.0), Quantities.ratePerSecond("200"))
    assertEquals(Right(200.0), Quantities.ratePerSecond("200/s"))
    assertEquals(266.0 / 60, Quantities.ratePerSecond("266/min").toOption.get, 1e-9)
    assertEquals(16000.0 / 3600, Quantities.ratePerSecond("16000 / h").toOption.get, 1e-9)
    assertTrue(Quantities.ratePerSecond("0/s").isLeft)
    assertTrue(Quantities.ratePerSecond("fast").isLeft)

  @Test def sizes(): Unit =
    assertEquals(Right(512L), Quantities.bytes("512"))
    assertEquals(Right(1000L), Quantities.bytes("1KB"))
    assertEquals(Right(4096L), Quantities.bytes("4KiB"))
    assertEquals(Right(1500000000L), Quantities.bytes("1.5GB"))
    assertTrue(Quantities.bytes("1XB").isLeft)
    assertTrue(Quantities.bytes("big").isLeft)
