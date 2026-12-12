package com.permitrack.app.data

import com.permitrack.app.model.PermissionSnapshot
import com.permitrack.app.model.RiskLevel

/**
 * Classificação determinística e offline de risco de permissões Android.
 *
 * Os nomes são os valores literais de `android.Manifest.permission.*`,
 * escritos como texto para este arquivo não depender do Android SDK e poder
 * ser testado na JVM comum (ver `demo/` e os testes unitários).
 *
 * Correção central da 0.3.0: na 0.2.0 o repositório passava
 * `PermissionInfo.protection.toString()`, ou seja `"1"` para permissões
 * perigosas, e a comparação `protection == "dangerous"` nunca era verdadeira
 * no aparelho. Toda permissão perigosa fora das listas fixas (localização
 * aproximada, Bluetooth scan, mídia, SMS recebido etc.) era classificada
 * como LOW. Agora o repositório traduz o inteiro com
 * [ProtectionLevel.fromAndroidProtection] e este classificador também
 * normaliza os valores numéricos legados por defesa em profundidade.
 */
object PermissionRiskClassifier {

    private fun p(name: String) = "android.permission.$name"

    private val critical = setOf(
        p("READ_SMS"), p("SEND_SMS"), p("RECEIVE_SMS"), p("RECEIVE_MMS"),
        p("RECORD_AUDIO"),
        p("ACCESS_FINE_LOCATION"), p("ACCESS_BACKGROUND_LOCATION"),
        // Acessos especiais que contornam o modelo normal de permissões:
        p("MANAGE_EXTERNAL_STORAGE"),   // todos os arquivos do aparelho
        p("SYSTEM_ALERT_WINDOW"),       // desenhar sobre outros apps (phishing)
        p("REQUEST_INSTALL_PACKAGES"),  // instalar outros aplicativos
        p("BIND_ACCESSIBILITY_SERVICE") // ler a tela e agir pelo usuário
    )

    private val high = setOf(
        p("CAMERA"),
        p("READ_CONTACTS"), p("WRITE_CONTACTS"), p("GET_ACCOUNTS"),
        p("READ_CALL_LOG"), p("WRITE_CALL_LOG"),
        p("READ_EXTERNAL_STORAGE"), p("WRITE_EXTERNAL_STORAGE"),
        p("READ_MEDIA_IMAGES"), p("READ_MEDIA_VIDEO"), p("READ_MEDIA_AUDIO"),
        p("ACCESS_MEDIA_LOCATION"),
        p("BLUETOOTH_CONNECT"), p("BLUETOOTH_SCAN"), p("BLUETOOTH_ADVERTISE"),
        p("NEARBY_WIFI_DEVICES"),
        p("BODY_SENSORS"),
        p("READ_PHONE_NUMBERS"), p("CALL_PHONE"),
        p("PACKAGE_USAGE_STATS"), p("QUERY_ALL_PACKAGES")
    )

    private val medium = setOf(
        p("READ_CALENDAR"), p("WRITE_CALENDAR"),
        p("READ_PHONE_STATE"), p("ANSWER_PHONE_CALLS"), p("USE_SIP"),
        p("ADD_VOICEMAIL"), p("PROCESS_OUTGOING_CALLS"),
        p("POST_NOTIFICATIONS"),
        p("ACCESS_COARSE_LOCATION"),
        p("ACTIVITY_RECOGNITION"),
        p("READ_MEDIA_VISUAL_USER_SELECTED"),
        p("SCHEDULE_EXACT_ALARM"), p("USE_EXACT_ALARM"),
        p("REQUEST_IGNORE_BATTERY_OPTIMIZATIONS"),
        p("UWB_RANGING")
    )

    private val explanations = mapOf(
        p("READ_SMS") to "Pode ler suas mensagens SMS.",
        p("SEND_SMS") to "Pode enviar SMS, inclusive com custo.",
        p("RECEIVE_SMS") to "Pode ler SMS ao chegarem, incluindo códigos de verificação.",
        p("RECEIVE_MMS") to "Pode receber mensagens MMS.",
        p("RECORD_AUDIO") to "Pode capturar áudio do microfone.",
        p("ACCESS_FINE_LOCATION") to "Pode obter localização precisa (GPS).",
        p("ACCESS_BACKGROUND_LOCATION") to "Pode obter localização mesmo com o app fechado.",
        p("ACCESS_COARSE_LOCATION") to "Pode obter localização aproximada.",
        p("MANAGE_EXTERNAL_STORAGE") to "Pode acessar todos os arquivos do armazenamento.",
        p("SYSTEM_ALERT_WINDOW") to "Pode desenhar sobre outros aplicativos.",
        p("REQUEST_INSTALL_PACKAGES") to "Pode instalar outros aplicativos.",
        p("BIND_ACCESSIBILITY_SERVICE") to "Serviço de acessibilidade: pode ler a tela e agir por você.",
        p("CAMERA") to "Pode usar a câmera.",
        p("READ_CONTACTS") to "Pode ler seus contatos.",
        p("WRITE_CONTACTS") to "Pode alterar seus contatos.",
        p("GET_ACCOUNTS") to "Pode ver as contas cadastradas no aparelho.",
        p("READ_CALL_LOG") to "Pode ler o histórico de chamadas.",
        p("WRITE_CALL_LOG") to "Pode alterar o histórico de chamadas.",
        p("READ_EXTERNAL_STORAGE") to "Pode ler arquivos do armazenamento (modelo legado).",
        p("WRITE_EXTERNAL_STORAGE") to "Pode gravar arquivos no armazenamento (modelo legado).",
        p("READ_MEDIA_IMAGES") to "Pode ler suas fotos e imagens.",
        p("READ_MEDIA_VIDEO") to "Pode ler seus vídeos.",
        p("READ_MEDIA_AUDIO") to "Pode ler seus áudios e músicas.",
        p("READ_MEDIA_VISUAL_USER_SELECTED") to "Pode ler apenas as fotos/vídeos que você selecionou.",
        p("ACCESS_MEDIA_LOCATION") to "Pode ler a localização embutida nas suas fotos.",
        p("BLUETOOTH_CONNECT") to "Pode conectar-se a dispositivos Bluetooth pareados.",
        p("BLUETOOTH_SCAN") to "Pode procurar dispositivos Bluetooth próximos (pode revelar localização).",
        p("BLUETOOTH_ADVERTISE") to "Pode anunciar o aparelho via Bluetooth.",
        p("NEARBY_WIFI_DEVICES") to "Pode procurar dispositivos Wi-Fi próximos (pode revelar localização).",
        p("BODY_SENSORS") to "Pode ler sensores corporais (ex.: batimentos).",
        p("READ_PHONE_NUMBERS") to "Pode ler o número de telefone do aparelho.",
        p("CALL_PHONE") to "Pode fazer ligações sem passar pelo discador.",
        p("PACKAGE_USAGE_STATS") to "Pode ver estatísticas de uso dos outros aplicativos.",
        p("QUERY_ALL_PACKAGES") to "Pode enxergar todos os aplicativos instalados.",
        p("READ_CALENDAR") to "Pode ler seus eventos de calendário.",
        p("WRITE_CALENDAR") to "Pode criar e alterar eventos de calendário.",
        p("READ_PHONE_STATE") to "Pode ver estado do telefone e identificadores da linha.",
        p("ANSWER_PHONE_CALLS") to "Pode atender chamadas recebidas.",
        p("POST_NOTIFICATIONS") to "Pode enviar notificações.",
        p("ACTIVITY_RECOGNITION") to "Pode reconhecer atividade física (andar, correr, dirigir).",
        p("SCHEDULE_EXACT_ALARM") to "Pode agendar alarmes exatos que acordam o aparelho.",
        p("USE_EXACT_ALARM") to "Pode agendar alarmes exatos que acordam o aparelho.",
        p("REQUEST_IGNORE_BATTERY_OPTIMIZATIONS") to "Pode pedir para ignorar otimizações de bateria.",
        p("INTERNET") to "Pode acessar a internet.",
        p("ACCESS_NETWORK_STATE") to "Pode ver o estado da conexão de rede.",
        p("ACCESS_WIFI_STATE") to "Pode ver o estado do Wi-Fi.",
        p("VIBRATE") to "Pode vibrar o aparelho.",
        p("WAKE_LOCK") to "Pode manter o aparelho acordado.",
        p("FOREGROUND_SERVICE") to "Pode rodar serviço em primeiro plano com notificação.",
        p("RECEIVE_BOOT_COMPLETED") to "Pode iniciar junto com o aparelho.",
        p("USE_BIOMETRIC") to "Pode pedir autenticação biométrica.",
        p("USE_FINGERPRINT") to "Pode pedir autenticação por impressão digital.",
        p("NFC") to "Pode usar comunicação por aproximação (NFC).",
        p("FLASHLIGHT") to "Pode usar a lanterna."
    )

    /**
     * Classifica [name]. [protection] é o nível de proteção já traduzido
     * ("normal", "dangerous", "signature", "signatureOrSystem" ou
     * "unknown"); valores numéricos legados ("0".."3") também são aceitos.
     * [group] é o grupo da permissão informado pelo Android, quando houver.
     */
    fun classify(name: String, protection: String, group: String? = null): PermissionSnapshot {
        val normalized = ProtectionLevel.normalize(protection)
        val risk = when {
            name in critical -> RiskLevel.CRITICAL
            name in high || name.startsWith("android.permission.health.") -> RiskLevel.HIGH
            name in medium -> RiskLevel.MEDIUM
            // Rede de segurança: qualquer permissão perigosa ou privilegiada
            // que não esteja nas listas é, no mínimo, MEDIUM — nunca LOW.
            normalized == ProtectionLevel.DANGEROUS ||
                normalized == ProtectionLevel.SIGNATURE ||
                normalized == ProtectionLevel.SIGNATURE_OR_SYSTEM -> RiskLevel.MEDIUM
            else -> RiskLevel.LOW
        }
        return PermissionSnapshot(
            name = name,
            group = group,
            protection = normalized,
            risk = risk,
            explanation = explanation(name),
            potentiallyExcessive = risk == RiskLevel.HIGH || risk == RiskLevel.CRITICAL
        )
    }

    fun explanation(name: String): String =
        explanations[name]
            ?: if (name.startsWith("android.permission."))
                "Acesso declarado pelo aplicativo; revise o contexto de uso."
            else
                "Permissão personalizada de outro aplicativo; revise o contexto de uso."

    /** "android.permission.CAMERA" -> "CAMERA"; nomes personalizados ficam inteiros. */
    fun shortName(name: String): String = name.removePrefix("android.permission.")
}

/**
 * Tradução dos inteiros de `PermissionInfo.protection`
 * (PROTECTION_NORMAL=0, PROTECTION_DANGEROUS=1, PROTECTION_SIGNATURE=2,
 * PROTECTION_SIGNATURE_OR_SYSTEM=3) para os textos usados no banco e na UI.
 */
object ProtectionLevel {
    const val NORMAL = "normal"
    const val DANGEROUS = "dangerous"
    const val SIGNATURE = "signature"
    const val SIGNATURE_OR_SYSTEM = "signatureOrSystem"
    const val UNKNOWN = "unknown"

    fun fromAndroidProtection(protection: Int): String = when (protection) {
        0 -> NORMAL
        1 -> DANGEROUS
        2 -> SIGNATURE
        3 -> SIGNATURE_OR_SYSTEM
        else -> UNKNOWN
    }

    /** Aceita os textos canônicos e os inteiros legados gravados como texto. */
    fun normalize(protection: String): String = when (protection.trim().lowercase()) {
        NORMAL, "0" -> NORMAL
        DANGEROUS, "1" -> DANGEROUS
        SIGNATURE, "2" -> SIGNATURE
        "signatureorsystem", "signature_or_system", "3" -> SIGNATURE_OR_SYSTEM
        else -> UNKNOWN
    }
}
