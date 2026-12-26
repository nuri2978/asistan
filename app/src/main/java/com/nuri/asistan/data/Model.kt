package com.nuri.asistan.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import java.time.LocalDate
import java.time.temporal.IsoFields

/** Bir kalemin hangi planlama ufkuna ait olduğu. */
enum class Period(val label: String, val short: String) {
    WEEKLY("Haftalık", "Bu hafta"),
    MONTHLY("Aylık", "Bu ay"),
    LONG_TERM("Uzun vadeli", "Uzun vade");

    /** Dönemin bugünkü anahtarı: tekrarlayan kalemlerin "bu dönem alındı mı" kontrolü için. */
    fun currentKey(today: LocalDate = LocalDate.now()): String = when (this) {
        WEEKLY -> "%d-W%02d".format(today.get(IsoFields.WEEK_BASED_YEAR), today.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR))
        MONTHLY -> "%d-%02d".format(today.year, today.monthValue)
        LONG_TERM -> "all"
    }

    /** Dönemin başlangıç günü (harcama toplamları için). */
    fun start(today: LocalDate = LocalDate.now()): LocalDate = when (this) {
        WEEKLY -> today.minusDays((today.dayOfWeek.value - 1).toLong())
        MONTHLY -> today.withDayOfMonth(1)
        LONG_TERM -> LocalDate.of(2000, 1, 1)
    }
}

enum class Priority(val label: String) { LOW("Düşük"), NORMAL("Normal"), HIGH("Yüksek") }

enum class Category(val label: String) {
    HOME("Ev"),
    KITCHEN("Mutfak"),
    CLOTHING("Giyim"),
    ELECTRONICS("Elektronik"),
    HEALTH("Sağlık & Bakım"),
    EDUCATION("Eğitim & Kitap"),
    HOBBY("Hobi"),
    GIFT("Hediye"),
    VEHICLE("Araç"),
    BILLS("Fatura & Abonelik"),
    OTHER("Diğer"),
}

@Entity(indices = [Index("period")])
data class PlanItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val note: String = "",
    val category: Category = Category.OTHER,
    val period: Period = Period.MONTHLY,
    val priority: Priority = Priority.NORMAL,
    /** Birim başına tahmini fiyat (TL). 0 = girilmedi. */
    val estimatedPrice: Double = 0.0,
    val quantity: Int = 1,
    /** Haftalık/aylık kalemler her dönem yeniden listeye gelsin mi? */
    val recurring: Boolean = false,
    /** Alındığı dönemin anahtarı (Period.currentKey). null = alınmadı. */
    val boughtPeriodKey: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
) {
    val estimatedTotal: Double get() = estimatedPrice * quantity

    /** Bu dönem için alınmış sayılır mı? Tekrarlayanlar yeni dönemde otomatik "alınmadı"ya döner. */
    fun isBought(today: LocalDate = LocalDate.now()): Boolean =
        boughtPeriodKey != null && (!recurring || boughtPeriodKey == period.currentKey(today))
}

/** Gerçekleşen harcama kaydı: bir kalem "alındı" işaretlenince oluşur. */
@Entity(
    foreignKeys = [ForeignKey(
        entity = PlanItem::class, parentColumns = ["id"], childColumns = ["itemId"],
        onDelete = ForeignKey.SET_NULL,
    )],
    indices = [Index("itemId"), Index("date")],
)
data class Purchase(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val itemId: Long?,
    val name: String,
    val amount: Double,
    val period: Period,
    val category: Category,
    /** Gün olarak (LocalDate.toEpochDay). */
    val date: Long = LocalDate.now().toEpochDay(),
    val periodKey: String,
)

class Converters {
    @TypeConverter fun periodToString(p: Period) = p.name
    @TypeConverter fun stringToPeriod(s: String) = runCatching { Period.valueOf(s) }.getOrDefault(Period.MONTHLY)
    @TypeConverter fun priorityToString(p: Priority) = p.name
    @TypeConverter fun stringToPriority(s: String) = runCatching { Priority.valueOf(s) }.getOrDefault(Priority.NORMAL)
    @TypeConverter fun categoryToString(c: Category) = c.name
    @TypeConverter fun stringToCategory(s: String) = runCatching { Category.valueOf(s) }.getOrDefault(Category.OTHER)
}
