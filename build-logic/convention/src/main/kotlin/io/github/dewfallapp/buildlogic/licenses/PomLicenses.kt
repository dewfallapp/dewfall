package io.github.dewfallapp.buildlogic.licenses

import java.io.File
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element
import org.w3c.dom.Node

/** The licenses that [pom] names itself. A license that only its parent names doesn't count. */
internal fun pomLicenses(pom: File): List<PomLicense> {
    val factory = DocumentBuilderFactory.newInstance()
    // A POM comes from outside, so it may not make the parser read other files or addresses.
    factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
    factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "")
    factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "")
    val project = factory.newDocumentBuilder().parse(pom).documentElement
    return project
        .children("licenses")
        .flatMap { it.children("license") }
        .map { license -> PomLicense(license.text("name"), license.text("url")) }
}

private fun Element.children(name: String): List<Element> {
    val nodes = childNodes
    return (0 until nodes.length)
        .map { nodes.item(it) }
        .filter { it.nodeType == Node.ELEMENT_NODE && it.nodeName == name }
        .map { it as Element }
}

private fun Element.text(name: String): String =
    children(name).firstOrNull()?.textContent.orEmpty().trim()
