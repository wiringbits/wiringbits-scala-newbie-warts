package net.wiringbits.warts.layering

import java.util.regex.Pattern

final case class LayeringError(message: String)

object LayeringRules {

  /** Decides whether a reference from `fromClass` (a top level class in `fromPkg`) to `toClass` (a top level class in
    * `toPkg`) breaks the layering: a layer may only reference the layers listed in its `calls`, and every class under
    * the roots must belong to a layer, as caller or callee.
    *
    * @param sameFile
    *   both classes are defined in the same source file
    */
  def verdict(
      config: LayeringConfig,
      fromPkg: String,
      fromClass: String,
      toPkg: String,
      toClass: String,
      sameFile: Boolean
  ): Option[LayeringError] = {
    if (fromPkg == toPkg && fromClass == toClass) None
    else if (isPackageLevel(fromClass) || isPackageLevel(toClass)) None
    else if (!config.roots.exists(inPackage(toPkg, _))) None
    else
      layerOf(config, s"$toPkg.$toClass") match {
        case None =>
          Some(
            LayeringError(
              s"$fromClass must not call $toClass, its package $toPkg belongs to no layer; add it to a layer."
            )
          )
        case Some(toLayer) =>
          layerOf(config, s"$fromPkg.$fromClass") match {
            case None if config.roots.exists(inPackage(fromPkg, _)) =>
              Some(
                LayeringError(
                  s"$fromClass must not call $toClass, the caller package $fromPkg belongs to no layer; add it to a layer."
                )
              )
            case None => None
            case Some(fromLayer) =>
              if (fromLayer.calls(toLayer.name)) None
              else if (fromLayer == toLayer && config.allowSameFileSiblings && sameFile) None
              else if (fromLayer == toLayer)
                Some(
                  LayeringError(
                    s"$fromClass must not call sibling $toClass, ${fromLayer.name} does not call itself; shared logic belongs in a layer both can call."
                  )
                )
              else
                Some(
                  LayeringError(
                    s"$fromClass in ${fromLayer.name} must not call $toClass in ${toLayer.name}; ${fromLayer.name} calls ${describe(fromLayer.calls)}."
                  )
                )
          }
      }
  }

  /** The layer owning the fully qualified class name, the longest matching `packages` entry wins.
    *
    * An entry matches a name when its segments match the leading segments of the name, a `*` matches any characters
    * within a segment: `controllers` and `controllers.Reverse*` both match `controllers.ReverseItems`.
    */
  def layerOf(config: LayeringConfig, className: String): Option[Layer] = {
    val segments = className.split('.')
    config.layers
      .flatMap(layer => layer.packages.filter(matches(segments, _)).map(entry => (entry.length, layer)))
      .maxByOption(_._1)
      .map(_._2)
  }

  private def matches(segments: Array[String], entry: String): Boolean = {
    val patterns = entry.split('.')
    patterns.length <= segments.length && patterns.indices.forall(i => segmentMatches(segments(i), patterns(i)))
  }

  private def segmentMatches(segment: String, pattern: String): Boolean =
    if (pattern.contains('*')) segment.matches(pattern.split("\\*", -1).map(Pattern.quote).mkString(".*"))
    else segment == pattern

  def inPackage(pkg: String, prefix: String): Boolean =
    pkg == prefix || pkg.startsWith(prefix + ".")

  private def describe(calls: Set[String]): String =
    if (calls.isEmpty) "no layer" else calls.toList.sorted.mkString(", ")

  // Package objects (named `package`) and Scala 3 top level definitions (wrapped in `<file>$package`) hold package wide
  // helpers shared by the layer, they are not peer classes of it.
  private def isPackageLevel(className: String): Boolean =
    className == "package" || className.endsWith("$package")
}
