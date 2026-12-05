package app.revanced.patches.ytpulse

import app.revanced.patcher.patch.PatchException
import app.revanced.patcher.patch.resourcePatch
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.OutputKeys
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult
import org.w3c.dom.Element
import org.w3c.dom.Node

private const val ORIGINAL_PACKAGE = "com.google.android.youtube"
private const val PULSE_PACKAGE = "com.ytpulse.youtube"

/**
 * Changes the Android launcher label and application package to YT PULSE.
 * Package-prefixed manifest authorities and permissions are updated as well.
 */
@Suppress("unused")
val ytPulseBrandingPatch = resourcePatch(
    name = "YT PULSE app name",
    description = "Changes the Android app label and package name to YT PULSE.",
) {
    compatibleWith("com.google.android.youtube"("20.40.45"))

    execute {
        val manifestFile: File = get("AndroidManifest.xml")
        val documentFactory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
        }
        val document = documentFactory.newDocumentBuilder().parse(manifestFile)

        val manifest = document.documentElement
            ?: throw PatchException("Could not find the manifest root element")

        manifest.setAttribute("package", PULSE_PACKAGE)

        val application = document.getElementsByTagName("application").item(0)
            as? Element
            ?: throw PatchException("Could not find the application element in AndroidManifest.xml")

        application.setAttributeNS(
            "http://schemas.android.com/apk/res/android",
            "android:label",
            "YT PULSE",
        )

        fun updatePackageAttributes(node: Node) {
            if (node.nodeType == Node.ELEMENT_NODE) {
                val element = node as Element
                val attributes = element.attributes
                for (i in 0 until attributes.length) {
                    val attribute = attributes.item(i)
                    if (attribute.nodeValue.contains(ORIGINAL_PACKAGE)) {
                        attribute.nodeValue = attribute.nodeValue.replace(
                            ORIGINAL_PACKAGE,
                            PULSE_PACKAGE,
                        )
                    }
                }
            }

            var child = node.firstChild
            while (child != null) {
                updatePackageAttributes(child)
                child = child.nextSibling
            }
        }

        updatePackageAttributes(manifest)

        val transformer = TransformerFactory.newInstance().newTransformer().apply {
            setOutputProperty(OutputKeys.ENCODING, "UTF-8")
            setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "no")
        }
        transformer.transform(DOMSource(document), StreamResult(manifestFile))
    }
}
