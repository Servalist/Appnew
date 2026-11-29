package com.example.data.compiler

import android.util.Base64
import com.example.data.model.LocalAsset
import org.json.JSONObject

object SingleFileHtmlCompiler {

    private const val THREE_CDN = "https://cdnjs.cloudflare.com/ajax/libs/three.js/r128/three.min.js"

    fun compile(
        title: String,
        htmlCode: String,
        cssCode: String,
        jsCode: String,
        assets: List<LocalAsset>,
        includeAndroidBridge: Boolean
    ): String {
        val safeTitle = escapeHtml(title.ifBlank { "ThreeForge Game" })

        val resolvedHtml = resolveAssetTokens(htmlCode, assets)
        val resolvedCss = resolveAssetTokens(cssCode, assets)

        val assetsMapJson = JSONObject().apply {
            assets.forEach { asset ->
                put(asset.name, asset.dataUri)
            }
        }.toString()

        val bridgeScript = if (includeAndroidBridge) {
            """
            (function() {
              const send = (lvl, args) => {
                try {
                  if (window.ThreeForgeAndroid && window.ThreeForgeAndroid.onConsole) {
                    const text = Array.from(args).map(a => {
                      if (typeof a === 'object') {
                        try { return JSON.stringify(a); } catch(_) { return String(a); }
                      }
                      return String(a);
                    }).join(' ');
                    window.ThreeForgeAndroid.onConsole(lvl, text);
                  }
                } catch(_) {}
              };
              const origLog = console.log, origWarn = console.warn, origErr = console.error;
              console.log = function() { send('LOG', arguments); origLog.apply(console, arguments); };
              console.warn = function() { send('WARN', arguments); origWarn.apply(console, arguments); };
              console.error = function() { send('ERR', arguments); origErr.apply(console, arguments); };
              window.addEventListener('error', function(e) {
                send('ERR', [e.message + ' (line ' + e.lineno + ')']);
              });
              window.addEventListener('unhandledrejection', function(e) {
                send('ERR', ['Unhandled Promise: ' + (e.reason && e.reason.message ? e.reason.message : e.reason)]);
              });
            })();
            """.trimIndent()
        } else ""

        return buildString {
            appendLine("<!DOCTYPE html>")
            appendLine("<html lang=\"en\">")
            appendLine("<head>")
            appendLine("  <meta charset=\"UTF-8\" />")
            appendLine("  <meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no\" />")
            appendLine("  <title>$safeTitle</title>")
            appendLine("  <style>")
            appendLine(resolvedCss)
            appendLine("  </style>")
            appendLine("</head>")
            appendLine("<body>")
            appendLine(resolvedHtml)
            appendLine("  <script>")
            appendLine("    window.THREEFORGE_ASSETS = $assetsMapJson;")
            if (bridgeScript.isNotBlank()) {
                appendLine(bridgeScript)
            }
            appendLine("  </script>")
            appendLine("  <script src=\"$THREE_CDN\"></script>")
            appendLine("  <script>")
            appendLine("    if (typeof THREE === 'undefined') {")
            appendLine("      const warn = document.createElement('div');")
            appendLine("      warn.style.cssText = 'position:fixed;bottom:12px;left:12px;right:12px;padding:10px 14px;background:#4c1419;color:#fecaca;border-radius:10px;font:12px sans-serif;z-index:9999;';")
            appendLine("      warn.textContent = 'Three.js CDN could not load. Connect to the internet to run WebGL scene.';")
            appendLine("      document.body.appendChild(warn);")
            appendLine("    } else {")
            appendLine("      try {")
            appendLine(jsCode)
            appendLine("      } catch (err) {")
            appendLine("        console.error(err && err.message ? err.message : String(err));")
            appendLine("      }")
            appendLine("    }")
            appendLine("  </script>")
            appendLine("</body>")
            appendLine("</html>")
        }
    }

    fun toDataUrl(compiledHtml: String): String {
        val bytes = compiledHtml.toByteArray(Charsets.UTF_8)
        val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
        return "data:text/html;charset=utf-8;base64,$encoded"
    }

    private fun resolveAssetTokens(source: String, assets: List<LocalAsset>): String {
        var result = source
        assets.forEach { asset ->
            result = result.replace("asset:${asset.name}", asset.dataUri)
        }
        return result
    }

    private fun escapeHtml(input: String): String =
        input.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
}
