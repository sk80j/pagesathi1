package com.example.data.model

import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.util.UUID

enum class BuilderBlockType(val labelHi: String, val labelEn: String) {
    HEADLINE("हेडलाइन", "Headline"),
    TEXT("टेक्स्ट", "Text"),
    IMAGE("इमेज", "Image"),
    VIDEO("वीडियो", "Video"),
    BUTTON("बटन (Join CTA)", "Button (Join CTA)"),
    LIST("बुलेट लिस्ट", "List"),
    CONTENT_BOX("कंटेंट बॉक्स", "Content Box"),
    SECTION("सेक्शन हेडर", "Section"),
    SPACER("स्पेसर", "Spacer"),
    FAQ("FAQ सवाल-जवाब", "FAQ"),
    TESTIMONIAL("टेस्टिमोनियल", "Testimonial"),
    FOOTER("फ़ुटर", "Footer")
}

data class BuilderBlock(
    val id: String = UUID.randomUUID().toString().take(8),
    val type: String, // BuilderBlockType.name
    val title: String = "",
    val body: String = "",
    val url: String = "",
    val accentHex: String = "#EA580C",
    val isJoinCta: Boolean = false
)

data class PageTemplate(
    val id: String,
    val categoryHi: String,
    val categoryEn: String,
    val subtitleHi: String,
    val subtitleEn: String,
    val defaultSeoTitle: String,
    val blocks: List<BuilderBlock>
)

object BuilderSerializer {
    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val listType = Types.newParameterizedType(List::class.java, BuilderBlock::class.java)
    private val adapter: JsonAdapter<List<BuilderBlock>> = moshi.adapter(listType)

    fun toJson(blocks: List<BuilderBlock>): String = adapter.toJson(blocks)

    fun fromJson(json: String?): List<BuilderBlock> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching { adapter.fromJson(json).orEmpty() }.getOrDefault(emptyList())
    }
}

object PageTemplatesCatalog {
    val allTemplates: List<PageTemplate> = listOf(
        PageTemplate(
            id = "blank",
            categoryHi = "खाली कैनवास",
            categoryEn = "Blank Canvas",
            subtitleHi = "शून्य से अपना खुद का लैंडिंग पेज बनाएं",
            subtitleEn = "Start fresh and drag-and-drop your own blocks",
            defaultSeoTitle = "My Landing Page",
            blocks = listOf(
                BuilderBlock(type = BuilderBlockType.HEADLINE.name, title = "आपका मुख्य शीर्षक यहाँ लिखें"),
                BuilderBlock(type = BuilderBlockType.TEXT.name, body = "अपने चैनल या समुदाय के बारे में सरल भाषा में बताएं।"),
                BuilderBlock(type = BuilderBlockType.BUTTON.name, title = "Telegram चैनल जॉइन करें", url = "", isJoinCta = true)
            )
        ),
        PageTemplate(
            id = "trading_forex",
            categoryHi = "ट्रेडिंग / फॉरेक्स",
            categoryEn = "Trading / Forex",
            subtitleHi = "मार्केट अपडेट्स और चार्ट एनालिसिस कम्युनिटी",
            subtitleEn = "Market outlook & chart education community",
            defaultSeoTitle = "Daily Market Research Community",
            blocks = listOf(
                BuilderBlock(type = BuilderBlockType.SECTION.name, title = "LIVE MARKET RESEARCH"),
                BuilderBlock(type = BuilderBlockType.HEADLINE.name, title = "दैनिक चार्ट एनालिसिस और रिस्क मैनेजमेंट सीखें"),
                BuilderBlock(type = BuilderBlockType.TEXT.name, body = "केवल शैक्षणिक उद्देश्यों के लिए निफ़्टी, बैंक निफ़्टी और ग्लोबल मार्केट सेटअप।"),
                BuilderBlock(type = BuilderBlockType.LIST.name, title = "आपको क्या मिलेगा:", body = "सुबह का प्री-मार्केट ब्रेकडाउन\nकी-लेवल्स और सपोर्ट-रेजिस्टेंस ज़ोन\nसाप्ताहिक रिस्क मैनेजमेंट चेकलिस्ट"),
                BuilderBlock(type = BuilderBlockType.BUTTON.name, title = "मुफ़्त Telegram चैनल जॉइन करें", url = "", isJoinCta = true),
                BuilderBlock(type = BuilderBlockType.FAQ.name, title = "क्या यह वित्तीय सलाह है?", body = "नहीं, सभी अपडेट्स केवल एजुकेशन और रिसर्च के लिए साझा किए जाते हैं।"),
                BuilderBlock(type = BuilderBlockType.FOOTER.name, body = "शैक्षणिक कम्युनिटी • मार्केट जोखिम के अधीन है")
            )
        ),
        PageTemplate(
            id = "education",
            categoryHi = "एजुकेशन",
            categoryEn = "Education",
            subtitleHi = "परीक्षा तैयारी, नोट्स और लाइव क्लास अपडेट",
            subtitleEn = "Exam prep notes, PDFs, and class alerts",
            defaultSeoTitle = "Free Exam Notes & Study Group",
            blocks = listOf(
                BuilderBlock(type = BuilderBlockType.SECTION.name, title = "EXAM PREP HUB"),
                BuilderBlock(type = BuilderBlockType.HEADLINE.name, title = "रोज़ाना फ्री PDF नोट्स और मॉक टेस्ट पाएं"),
                BuilderBlock(type = BuilderBlockType.TEXT.name, body = "SSC, बैंकिंग और स्टेट एग्जाम के लिए क्यूरेटेड करेंट अफेयर्स और रिवीज़न शीट्स।"),
                BuilderBlock(type = BuilderBlockType.BUTTON.name, title = "स्टडी ग्रुप जॉइन करें", url = "", isJoinCta = true),
                BuilderBlock(type = BuilderBlockType.TESTIMONIAL.name, title = "राहुल शर्मा, जयपुर", body = "रोज़ाना के शॉर्ट नोट्स से मेरी रिवीज़न स्पीड दोगुनी हो गई।"),
                BuilderBlock(type = BuilderBlockType.FOOTER.name, body = "स्टूडेंट कम्युनिटी • Page Sathi पर होस्टेड")
            )
        ),
        PageTemplate(
            id = "health_fitness",
            categoryHi = "हेल्थ / फ़िटनेस",
            categoryEn = "Health / Fitness",
            subtitleHi = "होम वर्कआउट और डाइट रूटीन ग्रुप",
            subtitleEn = "Home workout routines & balanced nutrition tips",
            defaultSeoTitle = "Daily Fitness & Nutrition Club",
            blocks = listOf(
                BuilderBlock(type = BuilderBlockType.HEADLINE.name, title = "30-दिन का होम फ़िटनेस और हेल्दी डाइट चैलेंज"),
                BuilderBlock(type = BuilderBlockType.CONTENT_BOX.name, title = "बिना जिम के फिट रहें", body = "रोज़ाना 20 मिनट के गाइडेड रूटीन, इंडियन वेज/नॉन-वेज मील आइडियाज़ और हैबिट ट्रैकर।"),
                BuilderBlock(type = BuilderBlockType.BUTTON.name, title = "फ़िटनेस चैनल से जुड़ें", url = "", isJoinCta = true),
                BuilderBlock(type = BuilderBlockType.FOOTER.name, body = "सामान्य स्वास्थ्य जानकारी • चिकित्सकीय सलाह का विकल्प नहीं")
            )
        ),
        PageTemplate(
            id = "business",
            categoryHi = "बिज़नेस",
            categoryEn = "Business",
            subtitleHi = "MSME ग्रोथ, मार्केटिंग और लीड जनरेशन",
            subtitleEn = "MSME growth playbooks & marketing frameworks",
            defaultSeoTitle = "Founders & Business Growth Hub",
            blocks = listOf(
                BuilderBlock(type = BuilderBlockType.HEADLINE.name, title = "अपने छोटे बिज़नेस को ऑनलाइन बढ़ाने के प्रैक्टिकल तरीके"),
                BuilderBlock(type = BuilderBlockType.LIST.name, title = "चैनल में शामिल हैं:", body = "साप्ताहिक ग्रोथ केस स्टडी\nकस्टमर रिटेंशन चेकलिस्ट\nफ्री टेम्पलेट्स और कैलकुलेटर"),
                BuilderBlock(type = BuilderBlockType.BUTTON.name, title = "बिज़नेस कम्युनिटी जॉइन करें", url = "", isJoinCta = true),
                BuilderBlock(type = BuilderBlockType.FOOTER.name, body = "बिज़नेस लर्निंग नेटवर्क")
            )
        ),
        PageTemplate(
            id = "career",
            categoryHi = "करियर",
            categoryEn = "Career",
            subtitleHi = "जॉब अलर्ट्स, रिज़्यूमे टिप्स और इंटरव्यू गाइड",
            subtitleEn = "Verified job alerts, resume reviews & interview prep",
            defaultSeoTitle = "Verified Career & Job Alerts",
            blocks = listOf(
                BuilderBlock(type = BuilderBlockType.HEADLINE.name, title = "फ्रेशर्स और अनुभवी प्रोफेशनल्स के लिए रोज़ाना जॉब अपडेट्स"),
                BuilderBlock(type = BuilderBlockType.TEXT.name, body = "ऑफ़-कैंपस ड्राइव, रिज़्यूमे टेम्पलेट्स और इंटरव्यू प्रश्न सीधे आपके फोन पर।"),
                BuilderBlock(type = BuilderBlockType.BUTTON.name, title = "जॉब अलर्ट चैनल जॉइन करें", url = "", isJoinCta = true),
                BuilderBlock(type = BuilderBlockType.FOOTER.name, body = "करियर सपोर्ट कम्युनिटी")
            )
        ),
        PageTemplate(
            id = "lifestyle",
            categoryHi = "लाइफ़स्टाइल",
            categoryEn = "Lifestyle",
            subtitleHi = "ट्रैवल, प्रोडक्टिविटी और पर्सनल ग्रोथ",
            subtitleEn = "Travel guides, daily habits & mindful living",
            defaultSeoTitle = "Modern Lifestyle & Productivity Club",
            blocks = listOf(
                BuilderBlock(type = BuilderBlockType.HEADLINE.name, title = "बेहतर आदतें, स्मार्ट ट्रैवल और प्रोडक्टिविटी आइडियाज़"),
                BuilderBlock(type = BuilderBlockType.TEXT.name, body = "सप्ताह में 3 बार चुनिंदा गाइड्स और उपयोगी संसाधन।"),
                BuilderBlock(type = BuilderBlockType.BUTTON.name, title = "कम्युनिटी जॉइन करें", url = "", isJoinCta = true),
                BuilderBlock(type = BuilderBlockType.FOOTER.name, body = "लाइफ़स्टाइल कलेक्टिव")
            )
        ),
        PageTemplate(
            id = "entertainment",
            categoryHi = "एंटरटेनमेंट",
            categoryEn = "Entertainment",
            subtitleHi = "क्रिएटर अपडेट्स, इवेंट्स और फैन क्लब",
            subtitleEn = "Creator releases, behind-the-scenes & fan club",
            defaultSeoTitle = "Creator Community & Live Drops",
            blocks = listOf(
                BuilderBlock(type = BuilderBlockType.HEADLINE.name, title = "नए एपिसोड्स, लाइव स्ट्रीम और एक्सक्लूसिव अपडेट्स सबसे पहले पाएं"),
                BuilderBlock(type = BuilderBlockType.VIDEO.name, title = "वेलकम ट्रेलर वीडियो", url = "https://example.com/trailer"),
                BuilderBlock(type = BuilderBlockType.BUTTON.name, title = "ऑफ़िशियल ग्रुप जॉइन करें", url = "", isJoinCta = true),
                BuilderBlock(type = BuilderBlockType.FOOTER.name, body = "क्रिएटर कम्युनिटी")
            )
        ),
        PageTemplate(
            id = "shopping",
            categoryHi = "शॉपिंग / डील्स",
            categoryEn = "Shopping / Deals",
            subtitleHi = "फ्लैश डील्स, कूपन और फेस्टिवल ऑफ़र",
            subtitleEn = "Curated price drops, coupons & festival offers",
            defaultSeoTitle = "Verified Daily Deals & Price Drops",
            blocks = listOf(
                BuilderBlock(type = BuilderBlockType.HEADLINE.name, title = "सबसे बेहतरीन ऑनलाइन डील्स और प्राइस ड्रॉप अलर्ट"),
                BuilderBlock(type = BuilderBlockType.TEXT.name, body = "इलेक्ट्रॉनिक्स, फैशन और होम एसेंशियल्स पर असली डिस्काउंट तुरंत पाएं।"),
                BuilderBlock(type = BuilderBlockType.BUTTON.name, title = "डील्स अलर्ट चैनल जॉइन करें", url = "", isJoinCta = true),
                BuilderBlock(type = BuilderBlockType.FOOTER.name, body = "डील्स और शॉपिंग अलर्ट्स")
            )
        )
    )

    fun byId(id: String): PageTemplate =
        allTemplates.firstOrNull { it.id == id } ?: allTemplates.first()
}
