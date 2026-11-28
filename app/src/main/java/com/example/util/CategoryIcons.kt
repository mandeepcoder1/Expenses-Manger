package com.example.util

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

data class CategoryIconOption(
    val key: String,
    val label: String,
    val icon: ImageVector
)

data class DefaultCategoryTemplate(
    val id: String,
    val name: String,
    val iconKey: String,
    val colorHex: String,
    val allocatedBudgetCents: Long,
    val sortOrder: Long
)

object CategoryCatalog {
    val iconOptions: List<CategoryIconOption> = listOf(
        CategoryIconOption("petrol", "Petrol", Icons.Rounded.LocalGasStation),
        CategoryIconOption("groceries", "Groceries", Icons.Rounded.ShoppingCart),
        CategoryIconOption("dining", "Dining", Icons.Rounded.Restaurant),
        CategoryIconOption("coffee", "Coffee", Icons.Rounded.LocalCafe),
        CategoryIconOption("transport", "Transport", Icons.Rounded.DirectionsBus),
        CategoryIconOption("shopping", "Shopping", Icons.Rounded.ShoppingBag),
        CategoryIconOption("bills", "Bills", Icons.Rounded.Bolt),
        CategoryIconOption("home", "Home", Icons.Rounded.Home),
        CategoryIconOption("health", "Health", Icons.Rounded.MedicalServices),
        CategoryIconOption("fitness", "Fitness", Icons.Rounded.FitnessCenter),
        CategoryIconOption("entertainment", "Fun", Icons.Rounded.Movie),
        CategoryIconOption("travel", "Travel", Icons.Rounded.Flight),
        CategoryIconOption("education", "Study", Icons.Rounded.School),
        CategoryIconOption("subscriptions", "Subs", Icons.Rounded.Subscriptions),
        CategoryIconOption("pets", "Pets", Icons.Rounded.Pets),
        CategoryIconOption("gifts", "Gifts", Icons.Rounded.CardGiftcard)
    )

    val colorPaletteHex: List<String> = listOf(
        "#F59E0B", // Amber (Petrol)
        "#10B981", // Emerald (Groceries)
        "#EF4444", // Coral Red (Dining)
        "#3B82F6", // Cobalt Blue (Transport)
        "#8B5CF6", // Violet (Shopping)
        "#06B6D4", // Cyan (Bills)
        "#EC4899", // Rose (Health)
        "#F97316", // Orange (Entertainment)
        "#14B8A6", // Teal
        "#6366F1"  // Indigo
    )

    val defaultTemplates: List<DefaultCategoryTemplate> = listOf(
        DefaultCategoryTemplate("cat_petrol", "Petrol & Fuel", "petrol", "#F59E0B", 15_000L, 0L),
        DefaultCategoryTemplate("cat_groceries", "Groceries", "groceries", "#10B981", 40_000L, 1L),
        DefaultCategoryTemplate("cat_dining", "Dining & Cafe", "dining", "#EF4444", 20_000L, 2L),
        DefaultCategoryTemplate("cat_transport", "Transport", "transport", "#3B82F6", 12_000L, 3L),
        DefaultCategoryTemplate("cat_shopping", "Shopping", "shopping", "#8B5CF6", 25_000L, 4L),
        DefaultCategoryTemplate("cat_bills", "Bills & Utilities", "bills", "#06B6D4", 30_000L, 5L),
        DefaultCategoryTemplate("cat_health", "Health", "health", "#EC4899", 10_000L, 6L),
        DefaultCategoryTemplate("cat_entertainment", "Entertainment", "entertainment", "#F97316", 12_000L, 7L)
    )

    fun iconFor(key: String): ImageVector =
        iconOptions.firstOrNull { it.key == key }?.icon ?: Icons.Rounded.ReceiptLong

    fun parseColor(hex: String, fallback: Color = Color(0xFF10B981)): Color {
        return try {
            Color(android.graphics.Color.parseColor(hex))
        } catch (_: Exception) {
            fallback
        }
    }
}
