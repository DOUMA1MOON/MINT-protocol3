package uz.mindprotocol

data class Task(
    val id: Int,
    val chapter: Int,
    val type: String,
    val difficulty: Int,
    val ru: String,
    val en: String,
    val uz: String,
    val ruOptions: List<String>,
    val enOptions: List<String>,
    val uzOptions: List<String>,
    val correct: Int,
    val seconds: Int = 30,
    val memoryRu: String? = null,
    val memoryEn: String? = null,
    val memoryUz: String? = null
)
