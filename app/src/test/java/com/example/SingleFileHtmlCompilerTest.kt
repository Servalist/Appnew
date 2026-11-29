package com.example

import com.example.data.compiler.SingleFileHtmlCompiler
import com.example.data.model.AssetKind
import com.example.data.model.LocalAsset
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SingleFileHtmlCompilerTest {

    @Test
    fun `compile embeds html css js and base64 assets into single html`() {
        val assets = listOf(
            LocalAsset(
                id = "a1",
                name = "hero.png",
                mimeType = "image/png",
                kind = AssetKind.IMAGE,
                sizeBytes = 128L,
                dataUri = "data:image/png;base64,AAAA",
                filePath = "/tmp/hero.png"
            )
        )

        val compiled = SingleFileHtmlCompiler.compile(
            title = "Space Dodge",
            htmlCode = "<img src=\"asset:hero.png\" />",
            cssCode = "body { margin: 0; }",
            jsCode = "console.log(THREEFORGE_ASSETS['hero.png']);",
            assets = assets,
            includeAndroidBridge = false
        )

        assertTrue(compiled.contains("<!DOCTYPE html>"))
        assertTrue(compiled.contains("<title>Space Dodge</title>"))
        assertTrue(compiled.contains("data:image/png;base64,AAAA"))
        assertTrue(compiled.contains("window.THREEFORGE_ASSETS ="))
        assertTrue(compiled.contains("three.min.js"))
        assertFalse(compiled.contains("window.ThreeForgeAndroid"))
    }

    @Test
    fun `toDataUrl produces base64 html data link`() {
        val url = SingleFileHtmlCompiler.toDataUrl("<html><body>Hi</body></html>")
        assertTrue(url.startsWith("data:text/html;charset=utf-8;base64,"))
    }
}
