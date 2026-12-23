package com.example.core.dictionary

import com.example.core.domain.model.SupportedLanguage.ARABIC
import com.example.core.domain.model.SupportedLanguage.ENGLISH
import com.example.core.domain.model.SupportedLanguage.TURKISH
import com.example.core.domain.model.TranslationDomain.NEWS
import com.example.core.domain.model.TranslationDomain.RELIGIOUS

/**
 * Curated initial offline terminology dataset covering Religious & Islamic Studies
 * and News / Journalism across all six direct translation directions (AR ↔ TR ↔ EN).
 *
 * Entries are used strictly as contextual translation guidance and consistency validation —
 * never as blind global string replacements.
 */
object BundledTerminologyDataset {

    val entries: List<TerminologyEntry> = listOf(
        // ==================== RELIGIOUS: AR -> TR ====================
        TerminologyEntry(
            id = "rel_ar_tr_ijtihad",
            originalTerm = "الاجتهاد",
            sourceLanguage = ARABIC,
            targetLanguage = TURKISH,
            domain = RELIGIOUS,
            category = TerminologyCategory.FIQH,
            preferredTranslation = "içtihat",
            alternativeTranslations = listOf("hukuki çıkarım"),
            definition = "Qualified juristic reasoning to derive a ruling from primary sources.",
            notes = "Islamic jurisprudence (usūl al-fiqh) technical term."
        ),
        TerminologyEntry(
            id = "rel_ar_tr_tawhid",
            originalTerm = "التوحيد",
            sourceLanguage = ARABIC,
            targetLanguage = TURKISH,
            domain = RELIGIOUS,
            category = TerminologyCategory.AQEEDAH,
            preferredTranslation = "tevhit",
            alternativeTranslations = listOf("Allah'ın birliği inancı"),
            definition = "The foundational creed of God's absolute oneness."
        ),
        TerminologyEntry(
            id = "rel_ar_tr_tafsir",
            originalTerm = "التفسير",
            sourceLanguage = ARABIC,
            targetLanguage = TURKISH,
            domain = RELIGIOUS,
            category = TerminologyCategory.TAFSIR,
            preferredTranslation = "tefsir",
            alternativeTranslations = listOf("Kur'an yorumu"),
            definition = "Scholarly exegesis and explanation of the Quran."
        ),
        TerminologyEntry(
            id = "rel_ar_tr_isnad",
            originalTerm = "الإسناد",
            sourceLanguage = ARABIC,
            targetLanguage = TURKISH,
            domain = RELIGIOUS,
            category = TerminologyCategory.HADITH,
            preferredTranslation = "isnat",
            alternativeTranslations = listOf("sened", "rivayet zinciri"),
            definition = "Chain of transmitters supporting a Hadith narration."
        ),
        TerminologyEntry(
            id = "rel_ar_tr_fiqh",
            originalTerm = "الفقه",
            sourceLanguage = ARABIC,
            targetLanguage = TURKISH,
            domain = RELIGIOUS,
            category = TerminologyCategory.FIQH,
            preferredTranslation = "fıkıh",
            alternativeTranslations = listOf("İslam hukuku"),
            definition = "Islamic jurisprudence derived from Quran, Sunnah, consensus, and analogy."
        ),
        TerminologyEntry(
            id = "rel_ar_tr_maqasid",
            originalTerm = "مقاصد الشريعة",
            sourceLanguage = ARABIC,
            targetLanguage = TURKISH,
            domain = RELIGIOUS,
            category = TerminologyCategory.FIQH,
            preferredTranslation = "makâsıdü'ş-şerîa",
            alternativeTranslations = listOf("İslam hukukunun amaçları"),
            definition = "Higher objectives and intents of Islamic law."
        ),
        TerminologyEntry(
            id = "rel_ar_tr_qiyas",
            originalTerm = "القياس",
            sourceLanguage = ARABIC,
            targetLanguage = TURKISH,
            domain = RELIGIOUS,
            category = TerminologyCategory.FIQH,
            preferredTranslation = "kıyas",
            alternativeTranslations = listOf("analojik akıl yürütme"),
            definition = "Analogical reasoning in Islamic jurisprudence."
        ),

        // ==================== RELIGIOUS: AR -> EN ====================
        TerminologyEntry(
            id = "rel_ar_en_ijtihad",
            originalTerm = "الاجتهاد",
            sourceLanguage = ARABIC,
            targetLanguage = ENGLISH,
            domain = RELIGIOUS,
            category = TerminologyCategory.FIQH,
            preferredTranslation = "ijtihad",
            alternativeTranslations = listOf("independent juristic reasoning"),
            definition = "Qualified juristic effort to derive legal rulings from primary texts.",
            notes = "Keep transliterated form 'ijtihad' in scholarly prose."
        ),
        TerminologyEntry(
            id = "rel_ar_en_tawhid",
            originalTerm = "التوحيد",
            sourceLanguage = ARABIC,
            targetLanguage = ENGLISH,
            domain = RELIGIOUS,
            category = TerminologyCategory.AQEEDAH,
            preferredTranslation = "tawhid",
            alternativeTranslations = listOf("divine oneness", "monotheism"),
            definition = "Affirmation of God's absolute oneness in creed and worship."
        ),
        TerminologyEntry(
            id = "rel_ar_en_isnad",
            originalTerm = "الإسناد",
            sourceLanguage = ARABIC,
            targetLanguage = ENGLISH,
            domain = RELIGIOUS,
            category = TerminologyCategory.HADITH,
            preferredTranslation = "isnad",
            alternativeTranslations = listOf("chain of transmission"),
            definition = "Authenticated sequence of narrators in Hadith sciences."
        ),
        TerminologyEntry(
            id = "rel_ar_en_maqasid",
            originalTerm = "مقاصد الشريعة",
            sourceLanguage = ARABIC,
            targetLanguage = ENGLISH,
            domain = RELIGIOUS,
            category = TerminologyCategory.FIQH,
            preferredTranslation = "maqasid al-shari'ah",
            alternativeTranslations = listOf("higher objectives of Islamic law"),
            definition = "Overarching purposes protected by Islamic jurisprudence."
        ),
        TerminologyEntry(
            id = "rel_ar_en_tafsir",
            originalTerm = "التفسير",
            sourceLanguage = ARABIC,
            targetLanguage = ENGLISH,
            domain = RELIGIOUS,
            category = TerminologyCategory.TAFSIR,
            preferredTranslation = "tafsir",
            alternativeTranslations = listOf("Quranic exegesis"),
            definition = "Scholarly interpretation and commentary on the Quran."
        ),
        TerminologyEntry(
            id = "rel_ar_en_sahih",
            originalTerm = "حديث صحيح",
            sourceLanguage = ARABIC,
            targetLanguage = ENGLISH,
            domain = RELIGIOUS,
            category = TerminologyCategory.HADITH,
            preferredTranslation = "sahih hadith",
            alternativeTranslations = listOf("authentic prophetic narration"),
            definition = "Hadith classification meeting strict chain and text authenticity criteria."
        ),

        // ==================== RELIGIOUS: TR <-> AR / EN ====================
        TerminologyEntry(
            id = "rel_tr_ar_ictihat",
            originalTerm = "içtihat",
            sourceLanguage = TURKISH,
            targetLanguage = ARABIC,
            domain = RELIGIOUS,
            category = TerminologyCategory.FIQH,
            preferredTranslation = "الاجتهاد",
            definition = "Turkish fiqh term corresponding to Arabic ijtihad."
        ),
        TerminologyEntry(
            id = "rel_tr_en_tefsir",
            originalTerm = "tefsir",
            sourceLanguage = TURKISH,
            targetLanguage = ENGLISH,
            domain = RELIGIOUS,
            category = TerminologyCategory.TAFSIR,
            preferredTranslation = "tafsir (Quranic exegesis)",
            alternativeTranslations = listOf("tafsir"),
            definition = "Scholarly Quranic commentary tradition."
        ),
        TerminologyEntry(
            id = "rel_en_ar_exegesis",
            originalTerm = "Quranic exegesis",
            sourceLanguage = ENGLISH,
            targetLanguage = ARABIC,
            domain = RELIGIOUS,
            category = TerminologyCategory.TAFSIR,
            preferredTranslation = "التفسير",
            definition = "Explanation and commentary on Quranic verses."
        ),
        TerminologyEntry(
            id = "rel_en_tr_jurisprudence",
            originalTerm = "Islamic jurisprudence",
            sourceLanguage = ENGLISH,
            targetLanguage = TURKISH,
            domain = RELIGIOUS,
            category = TerminologyCategory.FIQH,
            preferredTranslation = "fıkıh",
            alternativeTranslations = listOf("İslam hukuku"),
            definition = "Systematic legal reasoning in Islamic tradition."
        ),

        // ==================== NEWS: AR -> TR ====================
        TerminologyEntry(
            id = "news_ar_tr_ceasefire",
            originalTerm = "وقف إطلاق النار",
            sourceLanguage = ARABIC,
            targetLanguage = TURKISH,
            domain = NEWS,
            category = TerminologyCategory.MILITARY,
            preferredTranslation = "ateşkes",
            definition = "Formal or temporary suspension of active armed hostilities."
        ),
        TerminologyEntry(
            id = "news_ar_tr_sanctions",
            originalTerm = "عقوبات اقتصادية",
            sourceLanguage = ARABIC,
            targetLanguage = TURKISH,
            domain = NEWS,
            category = TerminologyCategory.ECONOMICS,
            preferredTranslation = "ekonomik yaptırımlar",
            definition = "Commercial or financial penalties imposed by states or international bodies."
        ),
        TerminologyEntry(
            id = "news_ar_tr_security_council",
            originalTerm = "مجلس الأمن",
            sourceLanguage = ARABIC,
            targetLanguage = TURKISH,
            domain = NEWS,
            category = TerminologyCategory.INSTITUTIONS,
            preferredTranslation = "Güvenlik Konseyi",
            definition = "United Nations Security Council."
        ),
        TerminologyEntry(
            id = "news_ar_tr_sovereignty",
            originalTerm = "السيادة الوطنية",
            sourceLanguage = ARABIC,
            targetLanguage = TURKISH,
            domain = NEWS,
            category = TerminologyCategory.POLITICS,
            preferredTranslation = "ulusal egemenlik",
            definition = "State's supreme authority over its territory and governance."
        ),
        TerminologyEntry(
            id = "news_ar_tr_inflation",
            originalTerm = "معدل التضخم",
            sourceLanguage = ARABIC,
            targetLanguage = TURKISH,
            domain = NEWS,
            category = TerminologyCategory.ECONOMICS,
            preferredTranslation = "enflasyon oranı",
            definition = "Measured rate of general price-level increase."
        ),

        // ==================== NEWS: AR -> EN ====================
        TerminologyEntry(
            id = "news_ar_en_ceasefire",
            originalTerm = "وقف إطلاق النار",
            sourceLanguage = ARABIC,
            targetLanguage = ENGLISH,
            domain = NEWS,
            category = TerminologyCategory.MILITARY,
            preferredTranslation = "ceasefire",
            definition = "Temporary or permanent halt in armed conflict."
        ),
        TerminologyEntry(
            id = "news_ar_en_sanctions",
            originalTerm = "عقوبات اقتصادية",
            sourceLanguage = ARABIC,
            targetLanguage = ENGLISH,
            domain = NEWS,
            category = TerminologyCategory.ECONOMICS,
            preferredTranslation = "economic sanctions",
            definition = "Trade and financial restrictions applied to a state or entity."
        ),
        TerminologyEntry(
            id = "news_ar_en_security_council",
            originalTerm = "مجلس الأمن",
            sourceLanguage = ARABIC,
            targetLanguage = ENGLISH,
            domain = NEWS,
            category = TerminologyCategory.INSTITUTIONS,
            preferredTranslation = "UN Security Council",
            alternativeTranslations = listOf("Security Council"),
            definition = "Principal UN organ responsible for international peace and security."
        ),
        TerminologyEntry(
            id = "news_ar_en_foreign_ministry",
            originalTerm = "وزارة الخارجية",
            sourceLanguage = ARABIC,
            targetLanguage = ENGLISH,
            domain = NEWS,
            category = TerminologyCategory.DIPLOMACY,
            preferredTranslation = "Ministry of Foreign Affairs",
            alternativeTranslations = listOf("Foreign Ministry"),
            definition = "Government ministry managing diplomacy and foreign policy."
        ),
        TerminologyEntry(
            id = "news_ar_en_inflation",
            originalTerm = "معدل التضخم",
            sourceLanguage = ARABIC,
            targetLanguage = ENGLISH,
            domain = NEWS,
            category = TerminologyCategory.ECONOMICS,
            preferredTranslation = "inflation rate",
            definition = "Percentage rise in the general price index."
        ),

        // ==================== NEWS: TR <-> AR / EN ====================
        TerminologyEntry(
            id = "news_tr_ar_ateskes",
            originalTerm = "ateşkes",
            sourceLanguage = TURKISH,
            targetLanguage = ARABIC,
            domain = NEWS,
            category = TerminologyCategory.MILITARY,
            preferredTranslation = "وقف إطلاق النار",
            definition = "Halt to military hostilities."
        ),
        TerminologyEntry(
            id = "news_tr_en_ateskes",
            originalTerm = "ateşkes",
            sourceLanguage = TURKISH,
            targetLanguage = ENGLISH,
            domain = NEWS,
            category = TerminologyCategory.MILITARY,
            preferredTranslation = "ceasefire",
            definition = "Suspension of fighting between warring parties."
        ),
        TerminologyEntry(
            id = "news_tr_en_enflasyon",
            originalTerm = "enflasyon oranı",
            sourceLanguage = TURKISH,
            targetLanguage = ENGLISH,
            domain = NEWS,
            category = TerminologyCategory.ECONOMICS,
            preferredTranslation = "inflation rate",
            definition = "Rate of consumer price index increase."
        ),
        TerminologyEntry(
            id = "news_en_ar_ceasefire",
            originalTerm = "ceasefire",
            sourceLanguage = ENGLISH,
            targetLanguage = ARABIC,
            domain = NEWS,
            category = TerminologyCategory.MILITARY,
            preferredTranslation = "وقف إطلاق النار",
            definition = "Agreed suspension of active hostilities."
        ),
        TerminologyEntry(
            id = "news_en_tr_ceasefire",
            originalTerm = "ceasefire",
            sourceLanguage = ENGLISH,
            targetLanguage = TURKISH,
            domain = NEWS,
            category = TerminologyCategory.MILITARY,
            preferredTranslation = "ateşkes",
            definition = "Agreed suspension of active hostilities."
        ),
        TerminologyEntry(
            id = "news_en_tr_sanctions",
            originalTerm = "economic sanctions",
            sourceLanguage = ENGLISH,
            targetLanguage = TURKISH,
            domain = NEWS,
            category = TerminologyCategory.ECONOMICS,
            preferredTranslation = "ekonomik yaptırımlar",
            definition = "Restrictive trade or banking penalties."
        ),
        TerminologyEntry(
            id = "news_en_ar_sanctions",
            originalTerm = "economic sanctions",
            sourceLanguage = ENGLISH,
            targetLanguage = ARABIC,
            domain = NEWS,
            category = TerminologyCategory.ECONOMICS,
            preferredTranslation = "عقوبات اقتصادية",
            definition = "Restrictive trade or financial measures."
        )
    )
}
