import Foundation
import JavaScriptCore
import CommonCrypto
import ComposeApp

/// Apple first-party JavaScriptCore runtime powering Legado 3.0 `<js>` and `@js:` book sources on iOS 16+.
/// Injects Legado's standard `java.*`, `cookie.*`, `source.*`, `book.*`, and `cache.*` APIs natively in Swift.
final class LegadoJsRuntime {
    private static let cacheLock = NSLock()
    private static var kvCache: [String: String] = [:]
    private static var sourceVars: [String: String] = [:]

    static func install() {
        MainViewControllerKt.registerJsEvaluator { script, result, baseUrl, sourceUrl, key, pageStr, ruleLookup in
            return evaluate(
                script: script,
                result: result,
                baseUrl: baseUrl,
                sourceUrl: sourceUrl,
                key: key,
                page: Int(pageStr) ?? 1,
                ruleLookup: ruleLookup
            )
        }
    }

    private static func evaluate(
        script: String,
        result: String,
        baseUrl: String,
        sourceUrl: String,
        key: String,
        page: Int,
        ruleLookup: @escaping (String, String) -> String
    ) -> String? {
        guard let ctx = JSContext() else { return nil }
        ctx.exceptionHandler = { _, _ in }

        var localVars: [String: String] = [:]
        var currentContent: String = result
        let effectiveBase = baseUrl.isEmpty ? sourceUrl : baseUrl

        // Inject basic Legado globals
        ctx.setObject(result, forKeyedSubscript: "result" as NSString)
        ctx.setObject(effectiveBase, forKeyedSubscript: "baseUrl" as NSString)
        ctx.setObject(key, forKeyedSubscript: "key" as NSString)
        ctx.setObject(page, forKeyedSubscript: "page" as NSString)

        // Helper Swift closures bridged into JS via clean @convention(block)
        let httpAjaxBlock: @convention(block) (String) -> String = { rawUrl in
            return performLegadoHttp(rawUrl: rawUrl, baseUrl: effectiveBase, methodOverride: nil, bodyOverride: nil, headerOverride: nil).body
        }
        let httpConnectBlock: @convention(block) (String, JSValue?) -> [String: Any] = { rawUrl, headerVal in
            let headerStr = headerVal?.isUndefined == false && headerVal?.isNull == false ? headerVal?.toString() : nil
            let resp = performLegadoHttp(rawUrl: rawUrl, baseUrl: effectiveBase, methodOverride: nil, bodyOverride: nil, headerOverride: headerStr)
            return [
                "body": resp.body,
                "url": resp.url,
                "code": resp.code,
                "raw": resp.body
            ]
        }
        let httpPostBlock: @convention(block) (String, String, JSValue?) -> [String: Any] = { rawUrl, bodyStr, headerVal in
            let headerStr = headerVal?.isUndefined == false && headerVal?.isNull == false ? headerVal?.toString() : nil
            let resp = performLegadoHttp(rawUrl: rawUrl, baseUrl: effectiveBase, methodOverride: "POST", bodyOverride: bodyStr, headerOverride: headerStr)
            return [
                "body": resp.body,
                "url": resp.url,
                "code": resp.code
            ]
        }
        let httpGetBlock: @convention(block) (String, JSValue?) -> [String: Any] = { rawUrl, headerVal in
            let headerStr = headerVal?.isUndefined == false && headerVal?.isNull == false ? headerVal?.toString() : nil
            let resp = performLegadoHttp(rawUrl: rawUrl, baseUrl: effectiveBase, methodOverride: "GET", bodyOverride: nil, headerOverride: headerStr)
            return [
                "body": resp.body,
                "url": resp.url,
                "code": resp.code
            ]
        }
        let putVarBlock: @convention(block) (String, String) -> String = { k, v in
            localVars[k] = v
            return v
        }
        let getVarBlock: @convention(block) (String) -> String = { k in
            return localVars[k] ?? ""
        }
        let setContentBlock: @convention(block) (String) -> Void = { html in
            currentContent = html
        }
        let getStringBlock: @convention(block) (String) -> String = { rule in
            return ruleLookup(currentContent, rule)
        }
        let base64EncodeBlock: @convention(block) (String) -> String = { str in
            return Data(str.utf8).base64EncodedString()
        }
        let base64DecodeBlock: @convention(block) (String) -> String = { str in
            let cleaned = str.trimmingCharacters(in: .whitespacesAndNewlines)
            guard let data = Data(base64Encoded: cleaned, options: .ignoreUnknownCharacters) else { return "" }
            return decodeBestText(data: data, charsetHint: nil)
        }
        let hexDecodeBlock: @convention(block) (String) -> String = { hex in
            guard let data = dataFromHex(hex) else { return "" }
            return decodeBestText(data: data, charsetHint: nil)
        }
        let hexEncodeBlock: @convention(block) (String) -> String = { str in
            return Data(str.utf8).map { String(format: "%02x", $0) }.joined()
        }
        let md5Block: @convention(block) (String) -> String = { str in
            return md5Hex(str)
        }
        let sha256Block: @convention(block) (String) -> String = { str in
            return sha256Hex(str)
        }
        let aesDecodeBlock: @convention(block) (String, String, String, String) -> String = { dataStr, keyStr, transformation, ivStr in
            return aesDecrypt(dataStr: dataStr, keyStr: keyStr, transformation: transformation, ivStr: ivStr, inputIsBase64: true)
        }
        let t2sBlock: @convention(block) (String) -> String = { str in
            let mutable = NSMutableString(string: str)
            CFStringTransform(mutable, nil, "Traditional-Simplified" as CFString, false)
            return mutable as String
        }
        let s2tBlock: @convention(block) (String) -> String = { str in
            let mutable = NSMutableString(string: str)
            CFStringTransform(mutable, nil, "Simplified-Traditional" as CFString, false)
            return mutable as String
        }
        let encodeUriBlock: @convention(block) (String, JSValue?) -> String = { str, encVal in
            let enc = encVal?.isUndefined == false ? (encVal?.toString() ?? "utf-8").lowercased() : "utf-8"
            if enc.contains("gb") {
                let cfEnc = CFStringConvertEncodingToNSStringEncoding(CFStringEncoding(CFStringEncodings.GB_18030_2000.rawValue))
                if let gbData = (str as NSString).data(using: cfEnc) {
                    return percentEncodeBytes(gbData)
                }
            }
            return str.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? str
        }
        let getCookieBlock: @convention(block) (String) -> String = { rawUrl in
            let target = resolveUrl(base: effectiveBase, relative: rawUrl)
            guard let url = URL(string: target),
                  let cookies = HTTPCookieStorage.shared.cookies(for: url) else { return "" }
            return cookies.map { "\($0.name)=\($0.value)" }.joined(separator: "; ")
        }
        let removeCookieBlock: @convention(block) (String) -> Void = { rawUrl in
            let target = resolveUrl(base: effectiveBase, relative: rawUrl)
            guard let url = URL(string: target),
                  let cookies = HTTPCookieStorage.shared.cookies(for: url) else { return }
            cookies.forEach { HTTPCookieStorage.shared.deleteCookie($0) }
        }
        let cacheGetBlock: @convention(block) (String) -> String = { k in
            cacheLock.lock()
            defer { cacheLock.unlock() }
            return kvCache[k] ?? ""
        }
        let cachePutBlock: @convention(block) (String, String) -> Void = { k, v in
            cacheLock.lock()
            defer { cacheLock.unlock() }
            kvCache[k] = v
        }
        let srcGetVarBlock: @convention(block) () -> String = {
            cacheLock.lock()
            defer { cacheLock.unlock() }
            return sourceVars[sourceUrl] ?? ""
        }
        let srcSetVarBlock: @convention(block) (String) -> Void = { v in
            cacheLock.lock()
            defer { cacheLock.unlock() }
            sourceVars[sourceUrl] = v
        }

        ctx.setObject(unsafeBitCast(httpAjaxBlock, to: AnyObject.self), forKeyedSubscript: "__legado_ajax" as NSString)
        ctx.setObject(unsafeBitCast(httpConnectBlock, to: AnyObject.self), forKeyedSubscript: "__legado_connect" as NSString)
        ctx.setObject(unsafeBitCast(httpPostBlock, to: AnyObject.self), forKeyedSubscript: "__legado_post" as NSString)
        ctx.setObject(unsafeBitCast(httpGetBlock, to: AnyObject.self), forKeyedSubscript: "__legado_get" as NSString)
        ctx.setObject(unsafeBitCast(putVarBlock, to: AnyObject.self), forKeyedSubscript: "__legado_put" as NSString)
        ctx.setObject(unsafeBitCast(getVarBlock, to: AnyObject.self), forKeyedSubscript: "__legado_getvar" as NSString)
        ctx.setObject(unsafeBitCast(setContentBlock, to: AnyObject.self), forKeyedSubscript: "__legado_setContent" as NSString)
        ctx.setObject(unsafeBitCast(getStringBlock, to: AnyObject.self), forKeyedSubscript: "__legado_getString" as NSString)
        ctx.setObject(unsafeBitCast(base64EncodeBlock, to: AnyObject.self), forKeyedSubscript: "__legado_b64enc" as NSString)
        ctx.setObject(unsafeBitCast(base64DecodeBlock, to: AnyObject.self), forKeyedSubscript: "__legado_b64dec" as NSString)
        ctx.setObject(unsafeBitCast(hexDecodeBlock, to: AnyObject.self), forKeyedSubscript: "__legado_hexdec" as NSString)
        ctx.setObject(unsafeBitCast(hexEncodeBlock, to: AnyObject.self), forKeyedSubscript: "__legado_hexenc" as NSString)
        ctx.setObject(unsafeBitCast(md5Block, to: AnyObject.self), forKeyedSubscript: "__legado_md5" as NSString)
        ctx.setObject(unsafeBitCast(sha256Block, to: AnyObject.self), forKeyedSubscript: "__legado_sha256" as NSString)
        ctx.setObject(unsafeBitCast(aesDecodeBlock, to: AnyObject.self), forKeyedSubscript: "__legado_aesdec" as NSString)
        ctx.setObject(unsafeBitCast(t2sBlock, to: AnyObject.self), forKeyedSubscript: "__legado_t2s" as NSString)
        ctx.setObject(unsafeBitCast(s2tBlock, to: AnyObject.self), forKeyedSubscript: "__legado_s2t" as NSString)
        ctx.setObject(unsafeBitCast(encodeUriBlock, to: AnyObject.self), forKeyedSubscript: "__legado_encuri" as NSString)
        ctx.setObject(unsafeBitCast(getCookieBlock, to: AnyObject.self), forKeyedSubscript: "__legado_getcookie" as NSString)
        ctx.setObject(unsafeBitCast(removeCookieBlock, to: AnyObject.self), forKeyedSubscript: "__legado_rmcookie" as NSString)
        ctx.setObject(unsafeBitCast(cacheGetBlock, to: AnyObject.self), forKeyedSubscript: "__legado_cache_get" as NSString)
        ctx.setObject(unsafeBitCast(cachePutBlock, to: AnyObject.self), forKeyedSubscript: "__legado_cache_put" as NSString)
        ctx.setObject(unsafeBitCast(srcGetVarBlock, to: AnyObject.self), forKeyedSubscript: "__legado_src_getvar" as NSString)
        ctx.setObject(unsafeBitCast(srcSetVarBlock, to: AnyObject.self), forKeyedSubscript: "__legado_src_setvar" as NSString)
        ctx.setObject(sourceUrl, forKeyedSubscript: "__legado_source_url" as NSString)

        // Bootstrap standard Legado JS shim objects (`java`, `cookie`, `source`, `book`, `cache`)
        let prelude = """
        function __wrapResp(r) {
            return {
                body: function() { return r.body || ''; },
                url: function() { return r.url || ''; },
                code: function() { return r.code || 0; },
                toString: function() { return r.body || ''; }
            };
        }
        var java = {
            ajax: function(u) { return __legado_ajax(String(u)); },
            ajaxAll: function(urls) {
                if (!Array.isArray(urls)) return [];
                return urls.map(function(u) { return __wrapResp(__legado_connect(String(u), null)); });
            },
            connect: function(u, h) { return __wrapResp(__legado_connect(String(u), h ? (typeof h === 'string' ? h : JSON.stringify(h)) : null)); },
            post: function(u, b, h) { return __wrapResp(__legado_post(String(u), String(b || ''), h ? (typeof h === 'string' ? h : JSON.stringify(h)) : null)); },
            put: function(k, v) { return __legado_put(String(k), String(v == null ? '' : v)); },
            get: function(k) {
                if (arguments.length === 1 && typeof k === 'string' && k.indexOf('http') !== 0) {
                    return __legado_getvar(k);
                }
                var h = arguments.length > 1 ? arguments[1] : null;
                return __wrapResp(__legado_get(String(k), h ? (typeof h === 'string' ? h : JSON.stringify(h)) : null));
            },
            setContent: function(c) { __legado_setContent(String(c == null ? '' : c)); },
            getString: function(rule) { return __legado_getString(String(rule || '')); },
            getStringList: function(rule) {
                var s = __legado_getString(String(rule || ''));
                return s ? s.split('\\n') : [];
            },
            base64Encode: function(s) { return __legado_b64enc(String(s == null ? '' : s)); },
            base64Decode: function(s) { return __legado_b64dec(String(s == null ? '' : s)); },
            hexDecodeToString: function(s) { return __legado_hexdec(String(s == null ? '' : s)); },
            hexEncodeToString: function(s) { return __legado_hexenc(String(s == null ? '' : s)); },
            md5Encode: function(s) { return __legado_md5(String(s == null ? '' : s)); },
            md5Encode16: function(s) { return __legado_md5(String(s == null ? '' : s)).substring(8, 24); },
            digestHex: function(s, alg) {
                var a = String(alg || 'md5').toLowerCase();
                return a.indexOf('256') >= 0 ? __legado_sha256(String(s || '')) : __legado_md5(String(s || ''));
            },
            aesDecodeToString: function(data, key, trans, iv) {
                return __legado_aesdec(String(data || ''), String(key || ''), String(trans || 'AES/CBC/PKCS5Padding'), String(iv || ''));
            },
            aesBase64DecodeToString: function(data, key, trans, iv) {
                return __legado_aesdec(String(data || ''), String(key || ''), String(trans || 'AES/CBC/PKCS5Padding'), String(iv || ''));
            },
            encodeURI: function(s, enc) { return __legado_encuri(String(s == null ? '' : s), enc ? String(enc) : 'utf-8'); },
            decodeURI: function(s) { try { return decodeURIComponent(String(s || '')); } catch(e) { return String(s || ''); } },
            t2s: function(s) { return __legado_t2s(String(s == null ? '' : s)); },
            s2t: function(s) { return __legado_s2t(String(s == null ? '' : s)); },
            timeFormat: function(ts) {
                var d = new Date(Number(ts) || Date.now());
                function p(n) { return n < 10 ? '0' + n : '' + n; }
                return d.getFullYear() + '-' + p(d.getMonth() + 1) + '-' + p(d.getDate()) + ' ' + p(d.getHours()) + ':' + p(d.getMinutes()) + ':' + p(d.getSeconds());
            },
            log: function(x) { return x; },
            toast: function(x) {}
        };
        var cookie = {
            getCookie: function(u) { return __legado_getcookie(String(u || baseUrl)); },
            getKey: function(u, k) {
                var all = __legado_getcookie(String(u || baseUrl));
                var parts = all.split(';');
                for (var i = 0; i < parts.length; i++) {
                    var kv = parts[i].trim().split('=');
                    if (kv[0] === k) return kv.slice(1).join('=');
                }
                return '';
            },
            removeCookie: function(u) { __legado_rmcookie(String(u || baseUrl)); }
        };
        var source = {
            bookSourceUrl: __legado_source_url,
            getKey: function() { return __legado_source_url; },
            getVariable: function() { return __legado_src_getvar(); },
            setVariable: function(v) { __legado_src_setvar(String(v == null ? '' : v)); },
            getLoginHeader: function() { return ''; },
            getLoginInfo: function() { return ''; }
        };
        var cache = {
            get: function(k) { return __legado_cache_get(String(k)); },
            put: function(k, v) { __legado_cache_put(String(k), String(v == null ? '' : v)); }
        };
        var book = {
            name: '', author: '', bookUrl: baseUrl, tocUrl: baseUrl, origin: __legado_source_url,
            getVariable: function(k) { return __legado_getvar('book_' + k); },
            putVariable: function(k, v) { __legado_put('book_' + k, String(v == null ? '' : v)); }
        };
        """
        ctx.evaluateScript(prelude)

        let val = ctx.evaluateScript(script)
        if ctx.exception != nil {
            return nil
        }
        guard let jsVal = val, !jsVal.isUndefined, !jsVal.isNull else {
            return nil
        }
        if jsVal.isString {
            return jsVal.toString()
        }
        if jsVal.isNumber || jsVal.isBoolean {
            return jsVal.toString()
        }
        // Serialize JS arrays & plain objects into JSON so AnalyzeRule can parse them cleanly!
        ctx.setObject(jsVal, forKeyedSubscript: "__legado_ret" as NSString)
        if let jsonStr = ctx.evaluateScript("JSON.stringify(__legado_ret)")?.toString(), jsonStr != "undefined" {
            return jsonStr
        }
        return jsVal.toString()
    }

    // --- Synchronous HTTP helper for `java.ajax` / `java.get` / `java.post` (called off main thread) ---

    private struct SyncHttpResp {
        let body: String
        let url: String
        let code: Int
    }

    private static func performLegadoHttp(
        rawUrl: String,
        baseUrl: String,
        methodOverride: String?,
        bodyOverride: String?,
        headerOverride: String?
    ) -> SyncHttpResp {
        var urlPart = rawUrl.trimmingCharacters(in: .whitespacesAndNewlines)
        var method = methodOverride ?? "GET"
        var bodyStr = bodyOverride
        var charsetHint: String? = nil
        var headers: [String: String] = [:]

        // Parse trailing Legado `,{...}` options if present
        if let optRange = urlPart.range(of: ",{"), urlPart.hasSuffix("}") {
            let jsonStr = String(urlPart[urlPart.index(after: optRange.lowerBound)...])
            urlPart = String(urlPart[..<optRange.lowerBound]).trimmingCharacters(in: .whitespacesAndNewlines)
            if let data = jsonStr.data(using: .utf8),
               let dict = try? JSONSerialization.jsonObject(with: data) as? [String: Any] {
                if let m = dict["method"] as? String, !m.isEmpty { method = m.uppercased() }
                if let c = dict["charset"] as? String, !c.isEmpty { charsetHint = c }
                if let b = dict["body"] as? String { bodyStr = b }
                if let hDict = dict["headers"] as? [String: Any] {
                    for (k, v) in hDict { headers[k] = "\(v)" }
                }
            }
        }

        if let hJson = headerOverride,
           let data = hJson.data(using: .utf8),
           let dict = try? JSONSerialization.jsonObject(with: data) as? [String: Any] {
            for (k, v) in dict { headers[k] = "\(v)" }
        }

        let resolved = resolveUrl(base: baseUrl, relative: urlPart)
        guard let url = URL(string: resolved) else {
            return SyncHttpResp(body: "", url: resolved, code: -1)
        }

        var req = URLRequest(url: url, cachePolicy: .reloadIgnoringLocalCacheData, timeoutInterval: 12.0)
        req.httpMethod = method
        var hasUa = false
        for (k, v) in headers {
            if k.lowercased() == "user-agent" { hasUa = true }
            req.setValue(v, forHTTPHeaderField: k)
        }
        if !hasUa {
            req.setValue("Mozilla/5.0 (iPhone; CPU iPhone OS 16_6 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/16.6 Mobile/15E148 Safari/604.1", forHTTPHeaderField: "User-Agent")
        }
        if let b = bodyStr {
            req.httpBody = b.data(using: .utf8)
            if !headers.keys.contains(where: { $0.lowercased() == "content-type" }) {
                let trimmedB = b.trimmingCharacters(in: .whitespacesAndNewlines)
                req.setValue(
                    (trimmedB.hasPrefix("{") || trimmedB.hasPrefix("["))
                        ? "application/json; charset=utf-8"
                        : "application/x-www-form-urlencoded; charset=utf-8",
                    forHTTPHeaderField: "Content-Type"
                )
            }
        }

        let sem = DispatchSemaphore(value: 0)
        var outResp = SyncHttpResp(body: "", url: resolved, code: -1)

        let task = URLSession.shared.dataTask(with: req) { data, response, _ in
            if let http = response as? HTTPURLResponse {
                let finalUrl = http.url?.absoluteString ?? resolved
                let text = data.map { decodeBestText(data: $0, charsetHint: charsetHint ?? http.textEncodingName) } ?? ""
                outResp = SyncHttpResp(body: text, url: finalUrl, code: http.statusCode)
            }
            sem.signal()
        }
        task.resume()
        _ = sem.wait(timeout: .now() + 13.0)
        return outResp
    }

    private static func resolveUrl(base: String, relative: String) -> String {
        let rel = relative.trimmingCharacters(in: .whitespacesAndNewlines)
        if rel.lowercased().hasPrefix("http://") || rel.lowercased().hasPrefix("https://") {
            return rel
        }
        if let baseUrl = URL(string: base), let full = URL(string: rel, relativeTo: baseUrl)?.absoluteURL {
            return full.absoluteString
        }
        return rel
    }

    private static func decodeBestText(data: Data, charsetHint: String?) -> String {
        let gbEnc = String.Encoding(rawValue: CFStringConvertEncodingToNSStringEncoding(CFStringEncoding(CFStringEncodings.GB_18030_2000.rawValue)))
        if let hint = charsetHint?.lowercased(), hint.contains("gb"),
           let gbText = String(data: data, encoding: gbEnc) {
            return gbText
        }
        if let utf8 = String(data: data, encoding: .utf8) {
            let head = String(utf8.prefix(1024)).lowercased()
            if (head.contains("charset=gb") || head.contains("charset=\"gb") || head.contains("charset='gb")),
               let gbText = String(data: data, encoding: gbEnc) {
                return gbText
            }
            return utf8
        }
        return String(data: data, encoding: gbEnc) ?? String(data: data, encoding: .isoLatin1) ?? ""
    }

    private static func md5Hex(_ string: String) -> String {
        let data = Data(string.utf8)
        var digest = [UInt8](repeating: 0, count: Int(CC_MD5_DIGEST_LENGTH))
        data.withUnsafeBytes { buf in
            _ = CC_MD5(buf.baseAddress, CC_LONG(data.count), &digest)
        }
        return digest.map { String(format: "%02x", $0) }.joined()
    }

    private static func sha256Hex(_ string: String) -> String {
        let data = Data(string.utf8)
        var digest = [UInt8](repeating: 0, count: Int(CC_SHA256_DIGEST_LENGTH))
        data.withUnsafeBytes { buf in
            _ = CC_SHA256(buf.baseAddress, CC_LONG(data.count), &digest)
        }
        return digest.map { String(format: "%02x", $0) }.joined()
    }

    private static func dataFromHex(_ hex: String) -> Data? {
        let clean = hex.trimmingCharacters(in: .whitespacesAndNewlines)
        guard clean.count % 2 == 0 else { return nil }
        var bytes = [UInt8]()
        bytes.reserveCapacity(clean.count / 2)
        var idx = clean.startIndex
        while idx < clean.endIndex {
            let next = clean.index(idx, offsetBy: 2)
            guard let b = UInt8(clean[idx..<next], radix: 16) else { return nil }
            bytes.append(b)
            idx = next
        }
        return Data(bytes)
    }

    private static func percentEncodeBytes(_ data: Data) -> String {
        var out = ""
        for b in data {
            let c = Int(b)
            let safe = (c >= 0x41 && c <= 0x5A) || (c >= 0x61 && c <= 0x7A) || (c >= 0x30 && c <= 0x39)
                || c == 0x2D || c == 0x5F || c == 0x2E || c == 0x7E
            if safe {
                out.append(Character(UnicodeScalar(c)!))
            } else {
                out.append(String(format: "%%%02X", b))
            }
        }
        return out
    }

    private static func aesDecrypt(
        dataStr: String,
        keyStr: String,
        transformation: String,
        ivStr: String,
        inputIsBase64: Bool
    ) -> String {
        let inputData: Data? = if inputIsBase64 {
            Data(base64Encoded: dataStr.trimmingCharacters(in: .whitespacesAndNewlines), options: .ignoreUnknownCharacters)
        } else {
            dataFromHex(dataStr)
        }
        guard let cipherData = inputData, !cipherData.isEmpty else { return "" }
        let keyData = Data(keyStr.utf8)
        guard keyData.count == kCCKeySizeAES128 || keyData.count == kCCKeySizeAES192 || keyData.count == kCCKeySizeAES256 else {
            return ""
        }
        let upper = transformation.uppercased()
        var options: CCOptions = 0
        if !upper.contains("NOPADDING") { options |= CCOptions(kCCOptionPKCS7Padding) }
        if upper.contains("ECB") { options |= CCOptions(kCCOptionECBMode) }

        let ivData = ivStr.isEmpty ? nil : Data(ivStr.utf8)
        let bufferSize = cipherData.count + kCCBlockSizeAES128
        var outBytes = [UInt8](repeating: 0, count: bufferSize)
        var outLength: size_t = 0

        let status = cipherData.withUnsafeBytes { cipherPtr in
            keyData.withUnsafeBytes { keyPtr in
                if let iv = ivData {
                    return iv.withUnsafeBytes { ivPtr in
                        CCCrypt(
                            CCOperation(kCCDecrypt),
                            CCAlgorithm(kCCAlgorithmAES),
                            options,
                            keyPtr.baseAddress, keyData.count,
                            ivPtr.baseAddress,
                            cipherPtr.baseAddress, cipherData.count,
                            &outBytes, bufferSize,
                            &outLength
                        )
                    }
                } else {
                    return CCCrypt(
                        CCOperation(kCCDecrypt),
                        CCAlgorithm(kCCAlgorithmAES),
                        options,
                        keyPtr.baseAddress, keyData.count,
                        nil,
                        cipherPtr.baseAddress, cipherData.count,
                        &outBytes, bufferSize,
                        &outLength
                    )
                }
            }
        }
        guard status == CCCryptorStatus(kCCSuccess) else { return "" }
        return String(data: Data(bytes: outBytes, count: outLength), encoding: .utf8) ?? ""
    }
}
