package org.codelabuk.databench.workload

import java.time.Duration

/** Parses the quantities workloads are written in: durations, rates and sizes. */
object Quantities:

  private val DurationPart = """(\d+(?:\.\d+)?)(ms|s|m|h)""".r
  private val RateText = """^\s*(\d+(?:\.\d+)?)\s*(?:/\s*(s|sec|second|m|min|minute|h|hour))?\s*$""".r
  private val SizeText = """^\s*(\d+(?:\.\d+)?)\s*([KMGT]?i?B)?\s*$""".r

  /**
   * `500ms`, `30s`, `1.5s`, `10m`, `1h`, `1m30s`, or a plain number = seconds.
   * Returns Left(problem) for anything else.
   */
  def duration(text: String): Either[String, Duration] =
    val t = text.trim
    if t.matches("""\d+(\.\d+)?""") then Right(nanos(t.toDouble * 1e9))
    else if t.nonEmpty && DurationPart.findAllMatchIn(t).map(_.matched).mkString == t then
      Right(DurationPart.findAllMatchIn(t).foldLeft(Duration.ZERO) { (acc, m) =>
        val n = m.group(1).toDouble
        acc.plus(nanos(m.group(2) match
          case "ms" => n * 1e6
          case "s"  => n * 1e9
          case "m"  => n * 60e9
          case "h"  => n * 3600e9
        ))
      })
    else Left(s"expected a duration such as 500ms, 30s, 10m, 1h or 1m30s - got '$text'")

  /** `200`, `200/s`, `266/min`, `16000/h` → operations per second. */
  def ratePerSecond(text: String): Either[String, Double] = text match
    case RateText(n, unit) =>
      val v = n.toDouble
      val perSecond = Option(unit).getOrElse("s") match
        case "s" | "sec" | "second"    => v
        case "m" | "min" | "minute"    => v / 60
        case "h" | "hour"              => v / 3600
      if perSecond > 0 then Right(perSecond) else Left(s"a rate must be above 0 - got '$text'")
    case _ => Left(s"expected a rate such as 200/s, 266/min or 16000/h - got '$text'")

  /** `512`, `1KB`, `4KiB`, `10MB`, `1.5GB` → bytes (KB = 1000, KiB = 1024). */
  def bytes(text: String): Either[String, Long] = text match
    case SizeText(n, unit) =>
      val factor: Double = Option(unit).getOrElse("B") match
        case "B"   => 1
        case "KB"  => 1e3
        case "MB"  => 1e6
        case "GB"  => 1e9
        case "TB"  => 1e12
        case "KiB" => 1024d
        case "MiB" => math.pow(1024, 2)
        case "GiB" => math.pow(1024, 3)
        case "TiB" => math.pow(1024, 4)
        case other => return Left(s"unknown size unit '$other' - use B, KB, MB, GB, TB or KiB, MiB, GiB, TiB")
      Right(math.round(n.toDouble * factor))
    case _ => Left(s"expected a size such as 512, 1KB, 4KiB or 10GB - got '$text'")

  private def nanos(n: Double): Duration = Duration.ofNanos(math.round(n))
