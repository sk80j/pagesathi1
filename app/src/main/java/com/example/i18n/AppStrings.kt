package com.example.i18n

enum class AppLang(val code: String) {
    HI("hi"),
    EN("en");

    companion object {
        fun fromCode(code: String?): AppLang =
            if (code.equals("en", ignoreCase = true)) EN else HI
    }
}

/**
 * Simple, readable bilingual copy helper. Hindi is default across Page Sathi.
 */
fun t(lang: AppLang, hi: String, en: String): String =
    if (lang == AppLang.HI) hi else en

object PageSathiCopy {
    fun disclaimer(lang: AppLang) = t(
        lang,
        "Page Sathi एक स्वतंत्र SaaS प्लेटफ़ॉर्म है और यह Meta या Telegram से संबद्ध नहीं है।",
        "Page Sathi is an independent platform and is not affiliated with Meta or Telegram."
    )

    fun setupRequired(lang: AppLang) = t(lang, "सेटअप आवश्यक है", "Setup required")

    fun tooltipVisitorsVsClicks(lang: AppLang) = t(
        lang,
        "यूनिक विज़िटर (लोग) और कुल क्लिक अलग-अलग हैं। एक ही व्यक्ति कई बार बटन पर क्लिक कर सकता है, इसलिए कुल क्लिक यूनिक विज़िटर से ज़्यादा हो सकते हैं।",
        "Unique visitors and total clicks are different metrics. One visitor can click multiple times, so total clicks may exceed unique visitors."
    )

    fun tooltipClickNotConversion(lang: AppLang) = t(
        lang,
        "पेज विज़िट, बटन क्लिक, Telegram खोलना या बिना रिक्वेस्ट भेजे वापस आना कन्वर्ज़न नहीं माना जाता। केवल Telegram से प्राप्त वैध join request ही इवेंट बनाती है।",
        "A page visit, button click, opening Telegram, or returning without sending a join request is NOT a conversion. Only a verified Telegram join_request update counts."
    )

    fun tooltipRequestVsMember(lang: AppLang) = t(
        lang,
        "Join request मिलना, एडमिन द्वारा approve करना और Confirmed member बनना तीन अलग स्थितियां हैं। बिना Telegram पुष्टि के किसी को सदस्य नहीं बताया जाता।",
        "Join request received, admin approved, and confirmed member are separate statuses. Membership is only counted when Telegram reliably confirms it."
    )

    fun tooltipMetaDelivery(lang: AppLang) = t(
        lang,
        "Telegram रिक्वेस्ट मिलने के बाद ही Meta Conversions API इवेंट भेजा जाता है। 'Meta Accepted' तभी दिखता है जब Meta सर्वर से पुष्टि (events_received) मिलती है।",
        "Meta Conversions API events are sent only after a matching Telegram join request is verified. 'Meta Accepted' is shown only when Meta confirms receipt."
    )

    fun webhookSingleBotWarning(lang: AppLang) = t(
        lang,
        "चेतावनी: एक Telegram Bot में केवल एक ही Webhook सेट हो सकता है। पहले से उपयोग हो रहे बॉट का Webhook बदलने से दूसरी सेवा बंद हो सकती है। हमेशा एक नया समर्पित बॉट उपयोग करें।",
        "Warning: A Telegram bot supports only one webhook at a time. Changing an existing webhook may disrupt another service. Always use a dedicated bot."
    )

    fun previewDisabledNotice(lang: AppLang) = t(
        lang,
        "प्रीव्यू मोड: इस सैंडबॉक्स प्रीव्यू में बाहरी लिंक, असुरक्षित स्क्रिप्ट और लाइव ट्रैकिंग अक्षम रहते हैं।",
        "Preview Mode: External links, restricted scripts, and live tracking are disabled in this sandboxed preview."
    )

    fun noAutoPayNotice(lang: AppLang) = t(
        lang,
        "कोई AutoPay, ऑटो-डेबिट या कार्ड मैंडेट नहीं है। भुगतान पूरी तरह मैनुअल UPI द्वारा है और एडमिन सत्यापन के बाद ही प्लान सक्रिय होता है।",
        "No AutoPay, recurring charge, or card mandate. Payments are 100% manual via UPI and plans activate only after admin verification."
    )

    fun neverSharePinNotice(lang: AppLang) = t(
        lang,
        "Page Sathi कभी भी आपका UPI PIN, बैंकिंग पासवर्ड या कार्ड PIN नहीं मांगता।",
        "Page Sathi never asks for or stores your UPI PIN, banking password, or card PIN."
    )

    fun pasteSmartLinkHint(lang: AppLang) = t(
        lang,
        "इस लिंक को अपने Telegram Join बटन में पेस्ट करें।",
        "Paste this link into your Telegram Join button."
    )
}
