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

/**
 * Changes the Android launcher label to YT PULSE.
 *
 * The YouTube package name and Google sign-in integration remain unchanged.
 */
@Suppress("unused")
val ytPulseBrandingPatch = resourcePatch(
    name = "YT PULSE app name",
    description = "Changes the Android app label to YT PULSE.",
) {
    compatibleWith("com.google.android.youtube"("20.05.46"))

    execute {
        val manifestFile: File = get("AndroidManifest.xml")
        val document = DocumentBuilderFactory.newInstance()
            .newDocumentBuilder()
            .parse(manifestFile)

        val application = document.getElementsByTagName("application").item(0)
            as? Element
            ?: throw PatchException("Could not find the application element in AndroidManifest.xml")

        application.setAttributeNS(
            "http://schemas.android.com/apk/res/android",
            "android:label",
            "YT PULSE",
        )

        val transformer = TransformerFactory.newInstance().newTransformer().apply {
            setOutputProperty(OutputKeys.ENCODING, "UTF-8")
            setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "no")
        }
        transformer.transform(DOMSource(document), StreamResult(manifestFile))
    }
}
