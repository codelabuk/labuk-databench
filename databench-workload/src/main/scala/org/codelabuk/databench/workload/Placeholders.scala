package org.codelabuk.databench.workload

import org.codelabuk.databench.spi.InvalidWorkloadException

/**
 * `${NAME}` and `${NAME:default}` in workload text, resolved before parsing from the given variables (command-line
 * `--set NAME=value`, then system properties, then environment variables). A missing variable without a default is
 * an error that names it - a benchmark must never run against the wrong endpoint silently.
 */
object Placeholders:

  private val Pattern = """\$\{([A-Za-z0-9_.\-]+)(?::([^}]*))?}""".r

  def resolve(text: String, variables: String => Option[String]): String =
    Pattern.replaceAllIn(text, m =>
      val name = m.group(1)
      val value = variables(name).orElse(Option(m.group(2))).getOrElse {
        throw InvalidWorkloadException("", s"""variable "$${$name}" is not set - pass --set $name=... or set environment variable $name""")
      }
      java.util.regex.Matcher.quoteReplacement(value)
    )

  /** --set values first, then system properties, then the environment. */
  def defaultVariables(overrides: Map[String, String]): String => Option[String] =
    name => overrides.get(name).orElse(sys.props.get(name)).orElse(sys.env.get(name))
