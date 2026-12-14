package jp.a09848281.voiceclone

import java.net.URI

object SpaceUrl {
    fun normalize(raw: String): String {
        val value = raw.trim()
        require(value.isNotEmpty()) { "Hugging Face Space のURLを設定してください。" }
        val uri = runCatching { URI(value) }
            .getOrElse { throw IllegalArgumentException("URLの形式が正しくありません。") }
        require(uri.scheme.equals("https", ignoreCase = true)) {
            "安全のため https:// のURLだけを使用できます。"
        }
        val host = uri.host?.lowercase()
            ?: throw IllegalArgumentException("URLにホスト名がありません。")
        require(uri.userInfo == null) { "URLにユーザー名やパスワードを含めないでください。" }

        if (host == "huggingface.co" || host == "www.huggingface.co") {
            val parts = uri.path.trim('/').split('/')
            require(parts.size >= 3 && parts[0] == "spaces") {
                "Hugging Face のSpaceページURL（/spaces/所有者/Space名）を入力してください。"
            }
            val owner = parts[1]
            val space = parts[2]
            require(owner.matches(Regex("[A-Za-z0-9._-]+")) &&
                space.matches(Regex("[A-Za-z0-9._-]+"))) {
                "Spaceの所有者名またはSpace名が正しくありません。"
            }
            return "https://$owner-$space.hf.space"
        }

        require(host.endsWith(".hf.space")) {
            "Hugging Face Space のURLを入力してください。"
        }
        return "https://$host"
    }
}
