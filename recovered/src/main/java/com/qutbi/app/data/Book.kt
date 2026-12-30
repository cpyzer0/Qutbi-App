package com.qutbi.app.data

/** One PDF of a book: a whole book, a volume or an edition. [key] names the file. */
class Part(val key: String, val label: String, val url: String, val size: String)

class Book(
    val id: String,
    val title: String,
    val author: String,
    val category: String,
    val about: String,
    val parts: List<Part>,
    val featured: Boolean = false
)

private const val HOUSE = "https://d1.islamhouse.com/data/ar/ih_books/"
private const val ARCHIVE = "https://archive.org/download/"

private fun one(
    id: String, title: String, author: String, category: String, about: String,
    size: String, path: String, featured: Boolean = false
) = Book(id, title, author, category, about, listOf(Part(id, "", HOUSE + path, size)), featured)

const val MINE = "كتبي"

/** In the order the subjects are shown. */
val CATEGORIES = listOf("الحديث", "العقيدة", "الفقه", "السيرة والتاريخ", "الأذكار", "العربية", "التجويد", MINE)

private val BUKHARI = listOf("13.8", "10.1", "11.8", "11.1", "10.1", "11.4", "9.6", "9.9", "8.9", "9.8")
    .mapIndexed { index, size ->
        val n = index + 1
        Part(
            "bukhari_$n", "المجلد $n",
            ARCHIVE + "sahih-al-bukhari-arabic-full/sahih-al-bukhari-arabic-vol-$n.pdf", size
        )
    }

private val BIDAYA = listOf(
    "00" to "0.6", "01a" to "4.6", "01b" to "9.9", "02" to "15.6", "03" to "15.8", "04" to "19.6",
    "05" to "13.4", "06" to "13.1", "07" to "17.4", "08" to "12.4", "09" to "10.3", "10" to "14.5",
    "11" to "10.6", "12" to "10.6", "13" to "7.1", "14" to "12.0", "15" to "15.0", "16" to "13.7",
    "17" to "11.9", "18" to "8.0", "19" to "10.2", "20" to "18.3"
).map { (file, size) ->
    val label = when (file) {
        "00" -> "ملف التمهيد"
        "01a" -> "المجلد 1 (أ)"
        "01b" -> "المجلد 1 (ب)"
        else -> "المجلد " + file.toInt()
    }
    Part("bidaya_$file", label, ARCHIVE + "bidayawnihaya/Bidaya$file.pdf", size)
}

/** Inside each subject: the base texts first, then their explanations. */
val CATALOG = listOf(
    Book("bukhari", "صحيح البخاري", "الإمام البخاري", "الحديث",
        "الجامع المسند الصحيح، في عشرة مجلدات.", BUKHARI, true),
    one("muslim", "صحيح مسلم", "الإمام مسلم", "الحديث",
        "المسند الصحيح كاملاً في ملف واحد كبير.", "46.4", "single_01/ar_Sahih_Muslim.pdf", true),
    one("nawawi40", "الأربعون النووية", "الإمام النووي", "الحديث",
        "الأحاديث الأربعون مع زيادات ابن رجب.", "0.3",
        "parts/Forty_Nawawi_Hadith/ar_Forty_Nawawi_Hadith_alQasim.pdf", true),
    one("riyad", "رياض الصالحين", "الإمام النووي", "الحديث",
        "جامع لأحاديث العبادات والأخلاق والآداب.", "11.2", "single_01/ar_Riyad_usSaliheen.pdf", true),
    one("mukhtasar", "مختصر رياض الصالحين", "أحمد بن عثمان المزيد", "الحديث",
        "اختصار لكتاب رياض الصالحين.", "9.7", "single_01/ar_Mkhtsr_Riyad_AlSaliheen.pdf"),
    Book("usul", "ثلاثة الأصول وأدلتها", "محمد بن عبد الوهاب", "العقيدة",
        "مدخل مختصر لمعرفة العبد ربه ودينه ونبيه.",
        listOf(Part("usul", "", HOUSE + "single/risala_ar-tsalatsatul_usul-2.pdf", "1.2"))),
    Book("tawhid", "كتاب التوحيد", "محمد بن عبد الوهاب", "العقيدة",
        "توحيد العبادة وأدلته من الكتاب والسنة.",
        listOf(
            Part("tawhid", "مراجعة هيثم سرحان", HOUSE + "single-03/ar-the-book-of-tawheed1.pdf", "2.3"),
            Part("tawhid_2", "طبعة ثانية", HOUSE + "single_01/ar_The_Book_of_Tawheed.pdf", "11.6")
        ), true),
    Book("kashf", "كشف الشبهات", "محمد بن عبد الوهاب", "العقيدة",
        "رد على الشبهات في توحيد العبادة.",
        listOf(
            Part("kashf", "تحقيق أبي العباس الشحري", HOUSE + "single_01/ar_Kashf_Alshubuhat2.pdf", "1.5"),
            Part("kashf_2", "تحقيق القاسم مع الحواشي", HOUSE + "single_010/ar-1875-ma3a-hawashy-pp.pdf", "17.1")
        )),
    one("wasitiya", "العقيدة الواسطية", "ابن تيمية", "العقيدة",
        "متن جامع في أصول الاعتقاد والأسماء والصفات.", "0.8", "single_010/ar-alaqidah-alwasetiyaa.pdf"),
    one("tahawiya", "العقيدة الطحاوية", "أبو جعفر الطحاوي", "العقيدة",
        "متن مختصر مشهور في العقيدة.", "0.4", "single_010/ar-alaqidah-altahaweah.pdf"),
    one("sharh_tahawiya", "شرح العقيدة الطحاوية", "ابن أبي العز الحنفي", "العقيدة",
        "شرح مفصل لمتن الطحاوية.", "9.4", "single/ar_explaining_al-aqida_al-tahaweia.pdf"),
    one("muminat", "تنبيهات على أحكام تختص بالمؤمنات", "صالح الفوزان", "الفقه",
        "أحكام المرأة المسلمة في الطهارة واللباس والعبادات والأسرة.", "2.9",
        "single_010/ar_Tnbeehat_3le_a7kam_tkhts_balmumnat.pdf"),
    one("raheeq", "الرحيق المختوم", "صفي الرحمن المباركفوري", "السيرة والتاريخ",
        "السيرة النبوية من المولد إلى الوفاة.", "", "single_010/ar-alraheq-almakhtum.pdf", true),
    Book("bidaya", "البداية والنهاية", "الإمام ابن كثير", "السيرة والتاريخ",
        "تاريخ من بدء الخلق إلى عصر المؤلف، طبعة دار ابن كثير.", BIDAYA),
    one("hisn", "حصن المسلم", "سعيد بن علي القحطاني", "الأذكار",
        "أذكار وأدعية اليوم والليلة.", "2.2", "single_01/ar_Hisn_Almuslim.pdf", true),
    one("adhkar", "الأذكار", "الإمام النووي", "الأذكار",
        "الأذكار النووية بتحقيق عامر ياسين.", "14.8", "single_01/ar_AnNawawia_Supplications.pdf"),
    one("nazm", "نظم الآجرومية", "عبيد ربه الشنقيطي", "العربية",
        "نظم موجز لمتن الآجرومية.", "9.1", "single3/ar_nazm_ajormia_Shanqetee.pdf"),
    one("ajrumiya", "حاشية الآجرومية", "عبد الرحمن بن قاسم", "العربية",
        "حاشية على متن الآجرومية في النحو.", "5.6", "single/ar_hashit_alagormiah.pdf"),
    one("jazariya", "الشرح الوجيز على المقدمة الجزرية", "غانم قدوري الحمد", "التجويد",
        "شرح ميسر لمنظومة ابن الجزري.", "9.3", "single5/ar_sharh_wagiz_gazareia.pdf")
)

/** The latest additions to the catalogue, newest first. */
val RECENT = listOf("bukhari", "muslim", "bidaya", "muminat", "tawhid", "usul", "kashf")
