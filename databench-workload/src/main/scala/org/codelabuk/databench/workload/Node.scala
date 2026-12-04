package org.codelabuk.databench.workload

import java.time.Duration

import scala.jdk.CollectionConverters.*

import com.fasterxml.jackson.databind.JsonNode
import org.codelabuk.databench.spi.InvalidWorkloadException

/**
 * A YAML node that knows where it is (e.g. `operations[1].fetch`), so every mistake is reported with its exact path,
 * and that rejects unknown keys (typos) instead of ignoring them.
 */
final class Node(val raw: JsonNode, val path: String):

  def fail(msg: String): Nothing = throw InvalidWorkloadException(path, msg)

  private def child(key: String) = if path.isEmpty then key else s"$path.$key"

  def isObject: Boolean = raw != null && raw.isObject
  def isArray: Boolean = raw != null && raw.isArray
  def isScalar: Boolean = raw != null && raw.isValueNode && !raw.isNull

  def has(key: String): Boolean = isObject && raw.has(key) && !raw.get(key).isNull
  def keys: List[String] = if isObject then raw.fieldNames().asScala.toList else Nil

  def get(key: String): Node =
    if !isObject then fail("expected a map")
    if !has(key) then Node(null, child(key)).fail("is required")
    Node(raw.get(key), child(key))

  def opt(key: String): Option[Node] = if has(key) then Some(get(key)) else None

  /** Fails on keys other than these - catches typos such as `duraton`. */
  def allowOnly(allowed: String*): Node =
    keys.find(k => !allowed.contains(k)).foreach { k =>
      Node(raw.get(k), child(k)).fail(s"unknown key - allowed here: ${allowed.sorted.mkString(", ")}")
    }
    this

  def text: String =
    if !isScalar then fail("expected a value, not a " + (if isObject then "map" else if isArray then "list" else "null"))
    raw.asText()

  def str(key: String): String = get(key).text
  def optStr(key: String): Option[String] = opt(key).map(_.text)

  def int: Int =
    if raw != null && raw.isIntegralNumber && raw.canConvertToInt then raw.asInt()
    else text.trim.toIntOption.getOrElse(fail(s"expected a whole number, got '$text'"))

  def duration: Duration = Quantities.duration(text).fold(fail, identity)

  def list: List[Node] =
    if !isArray then fail("expected a list")
    raw.elements().asScala.zipWithIndex.map((n, i) => Node(n, s"$path[$i]")).toList

  /** This subtree as plain Java values (Map, List, String, Long, Double, Boolean, null) for adapters. */
  def toJava: AnyRef = Node.toJava(raw)

object Node:
  def toJava(n: JsonNode): AnyRef =
    if n == null || n.isNull then null
    else if n.isObject then
      val m = new java.util.LinkedHashMap[String, AnyRef]()
      n.fields().asScala.foreach(e => m.put(e.getKey, toJava(e.getValue)))
      m
    else if n.isArray then
      val l = new java.util.ArrayList[AnyRef]()
      n.elements().asScala.foreach(e => l.add(toJava(e)))
      l
    else if n.isIntegralNumber then java.lang.Long.valueOf(n.asLong())
    else if n.isNumber then java.lang.Double.valueOf(n.asDouble())
    else if n.isBoolean then java.lang.Boolean.valueOf(n.asBoolean())
    else n.asText()
