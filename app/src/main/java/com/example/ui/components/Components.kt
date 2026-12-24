package com.example.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.RecipeCollection
import com.example.data.model.UserRecipe
import com.example.data.repository.PhotoRepository
import kotlinx.coroutines.CancellationException
import com.example.ui.theme.BepColors
import com.example.util.ImageLoaderHelper

val ScreenPadding = 20.dp

@Composable
fun BepSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Switch(checked = checked, onCheckedChange = onCheckedChange, modifier = modifier, enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Color.White, checkedTrackColor = BepColors.PrimaryContainer,
            checkedBorderColor = BepColors.Primary,
            uncheckedThumbColor = Color(0xFF705A4D), uncheckedTrackColor = Color(0xFFDDD2C9),
            uncheckedBorderColor = Color(0xFF927C6F),
            disabledUncheckedThumbColor = Color(0xFF9C8C82), disabledUncheckedTrackColor = BepColors.SurfaceContainer,
            disabledUncheckedBorderColor = Color(0xFFB5A79D)
        ))
}

@Composable
fun RecipeImage(
    imageKey: String?,
    modifier: Modifier = Modifier,
    contentDescription: String? = null
) {
    val context = LocalContext.current
    val sharedPhoto = imageKey?.startsWith(PhotoRepository.PHOTO_PREFIX) == true
    val imageBytes by produceState<ByteArray?>(initialValue = null, key1 = imageKey) {
        if (sharedPhoto) {
            value = try {
                PhotoRepository(context.applicationContext).download(imageKey.orEmpty())
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        }
    }
    Box(modifier) {
      AsyncImage(
        model = if (sharedPhoto) imageBytes else ImageLoaderHelper.imageModel(imageKey),
        contentDescription = contentDescription,
        contentScale = ContentScale.Crop,
        placeholder = painterResource(R.drawable.img_recipe_placeholder),
        error = painterResource(R.drawable.img_recipe_placeholder),
        modifier = Modifier.fillMaxSize()
    )
      if (imageKey == "illustration") Text("Ảnh minh họa", style = MaterialTheme.typography.labelSmall,
          color = BepColors.TextSecondary, modifier = Modifier.align(Alignment.BottomEnd)
              .background(BepColors.Background.copy(alpha = 0.92f)).padding(horizontal = 8.dp, vertical = 4.dp))
    }
}

@Composable
fun BepIcon(
    @DrawableRes icon: Int,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurface
) {
    Icon(painterResource(icon), contentDescription, modifier = modifier, tint = tint)
}

@Composable
fun Pill(
    text: String,
    modifier: Modifier = Modifier,
    container: Color = BepColors.PrimaryFixed,
    content: Color = BepColors.Primary,
    @DrawableRes icon: Int? = null
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(container)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            BepIcon(icon, null, Modifier.size(14.dp), tint = content)
            Spacer(Modifier.width(4.dp))
        }
        Text(
            text,
            color = content,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

/** Top bar for pushed (non-tab) screens: round back button + title + optional actions. */
@Composable
fun BepTopBar(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit = {}
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RoundIconButton(R.drawable.ic_back, "Quay lại", onBack)
        Spacer(Modifier.width(12.dp))
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        actions()
    }
}

@Composable
fun RoundIconButton(
    @DrawableRes icon: Int,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    container: Color = MaterialTheme.colorScheme.surface,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    size: Dp = 44.dp
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = container,
        border = BorderStroke(1.dp, BepColors.BorderSubtle),
        modifier = modifier.size(size)
    ) {
        Box(contentAlignment = Alignment.Center) {
            BepIcon(icon, contentDescription, Modifier.size(22.dp), tint = tint)
        }
    }
}

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    @DrawableRes icon: Int? = null,
    container: Color = BepColors.PrimaryContainer
) {
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(containerColor = container, contentColor = Color.White),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        modifier = modifier.heightIn(min = 52.dp)
    ) {
        if (loading) {
            CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
            Spacer(Modifier.width(10.dp))
        } else if (icon != null) {
            BepIcon(icon, null, Modifier.size(20.dp), tint = Color.White)
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    @DrawableRes icon: Int? = null
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, BepColors.BorderSubtle),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = BepColors.TextPrimary),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        if (icon != null) {
            BepIcon(icon, null, Modifier.size(18.dp), tint = BepColors.Primary)
            Spacer(Modifier.width(6.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionText: String? = null,
    onAction: () -> Unit = {}
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        if (actionText != null) {
            Text(
                actionText,
                color = BepColors.Primary,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onAction)
                    .padding(6.dp)
            )
        }
    }
}

@Composable
fun BepCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    color: Color = MaterialTheme.colorScheme.surface,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(20.dp)
    val border = BorderStroke(1.dp, BepColors.BorderSubtle)
    val colors = CardDefaults.cardColors(containerColor = color)
    val elevation = CardDefaults.cardElevation(
        defaultElevation = 0.dp,
        pressedElevation = 0.dp,
        focusedElevation = 0.dp,
        hoveredElevation = 0.dp,
        draggedElevation = 0.dp,
        disabledElevation = 0.dp
    )
    if (onClick != null) {
        Card(onClick = onClick, modifier = modifier, shape = shape, border = border, colors = colors, elevation = elevation) {
            content()
        }
    } else {
        Card(modifier = modifier, shape = shape, border = border, colors = colors, elevation = elevation) {
            content()
        }
    }
}

@Composable
fun FavoriteButton(favorite: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    RoundIconButton(
        icon = if (favorite) R.drawable.ic_heart_filled else R.drawable.ic_heart_outline,
        contentDescription = if (favorite) "Bỏ lưu" else "Lưu món",
        onClick = onClick,
        tint = if (favorite) BepColors.Error else BepColors.TextSecondary,
        container = Color.White.copy(alpha = 0.92f),
        size = 36.dp,
        modifier = modifier
    )
}

@Composable
fun FeaturedRecipeCard(
    recipe: UserRecipe,
    onClick: () -> Unit,
    onFavorite: () -> Unit,
    modifier: Modifier = Modifier
) {
    BepCard(onClick = onClick, modifier = modifier.width(260.dp)) {
        Column {
            Box {
                RecipeImage(
                    recipe.imageKey,
                    Modifier
                        .fillMaxWidth()
                        .height(160.dp)
                )
                if (recipe.matchPercent >= 0) Pill(
                    "${recipe.matchPercent}% nguyên liệu",
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp),
                    container = BepColors.SecondaryLight,
                    content = BepColors.Secondary
                )
                FavoriteButton(recipe.favorite, onFavorite, Modifier.align(Alignment.TopEnd).padding(8.dp))
            }
            Column(Modifier.padding(14.dp)) {
                Text(
                    recipe.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "⏱ ${recipe.totalMinutes}p • ${recipe.difficulty}",
                    style = MaterialTheme.typography.bodySmall,
                    color = BepColors.TextSecondary
                )
            }
        }
    }
}

@Composable
fun GridRecipeCard(
    recipe: UserRecipe,
    onClick: () -> Unit,
    onFavorite: () -> Unit,
    modifier: Modifier = Modifier
) {
    BepCard(onClick = onClick, modifier = modifier) {
        Column {
            Box {
                RecipeImage(
                    recipe.imageKey,
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(1.1f)
                )
                if (recipe.matchPercent >= 0) Pill(
                    "${recipe.matchPercent}% nguyên liệu",
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp),
                    container = BepColors.SecondaryLight,
                    content = BepColors.Secondary
                )
                FavoriteButton(recipe.favorite, onFavorite, Modifier.align(Alignment.TopEnd).padding(6.dp))
            }
            Column(Modifier.padding(12.dp)) {
                Text(
                    recipe.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.heightIn(min = 40.dp)
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "⏱ ${recipe.totalMinutes}p • ${recipe.difficulty}",
                    style = MaterialTheme.typography.bodySmall,
                    color = BepColors.TextSecondary
                )
            }
        }
    }
}

/** Two-column recipe grid emitted as rows of a LazyColumn (avoids nesting a lazy grid in a scroll). */
fun LazyListScope.recipeGrid(
    recipes: List<UserRecipe>,
    onRecipeClick: (UserRecipe) -> Unit,
    onFavoriteClick: (UserRecipe) -> Unit
) {
    items(recipes.chunked(2)) { row ->
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = ScreenPadding, vertical = 6.dp)
        ) {
            row.forEach { recipe ->
                GridRecipeCard(
                    recipe = recipe,
                    onClick = { onRecipeClick(recipe) },
                    onFavorite = { onFavoriteClick(recipe) },
                    modifier = Modifier.weight(1f)
                )
            }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
fun CollectionCard(collection: RecipeCollection, onClick: () -> Unit, modifier: Modifier = Modifier,
                   onDelete: (() -> Unit)? = null, deleting: Boolean = false) {
    BepCard(onClick = onClick, modifier = modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            RecipeImage(
                collection.coverKey,
                Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(14.dp))
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(collection.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    collection.subtitle.ifBlank { "Bộ sưu tập BếpAI" },
                    style = MaterialTheme.typography.bodySmall,
                    color = BepColors.TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(6.dp))
                Pill("${collection.recipeCount} công thức")
            }
            if (onDelete != null) CollectionDeleteButton(collection.title, deleting, onDelete)
        }
    }
}

@Composable
fun CollectionDeleteButton(title: String, deleting: Boolean, onDelete: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    TextButton(onClick = { confirm = true }, enabled = !deleting) {
        Text(if (deleting) "Đang xóa…" else "Xóa", color = BepColors.Error)
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        title = { Text("Xóa bộ sưu tập?") },
        text = { Text("Xóa “$title”? Các công thức vẫn được giữ trong Đã lưu. Bạn không thể khôi phục nhóm sau khi xóa.") },
        confirmButton = { TextButton(onClick = { confirm = false; onDelete() }, enabled = !deleting) { Text("Xóa bộ sưu tập", color = BepColors.Error) } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Hủy") } })
}

/** Single-select chip row (categories, filters). */
@Composable
fun ChoiceChipRow(
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyRow(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = ScreenPadding),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(options) { option ->
            BepFilterChip(option, option == selected, { onSelect(option) })
        }
    }
}

@Composable
fun BepFilterChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        shape = RoundedCornerShape(50),
        colors = FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.surface,
            labelColor = BepColors.TextPrimary,
            selectedContainerColor = BepColors.PrimaryContainer,
            selectedLabelColor = Color.White
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = BepColors.BorderSubtle,
            selectedBorderColor = BepColors.PrimaryContainer
        ),
        modifier = modifier
    )
}

@Composable
fun EmptyState(message: String, modifier: Modifier = Modifier, @DrawableRes icon: Int = R.drawable.ic_sparkle) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(BepColors.PrimaryFixed),
            contentAlignment = Alignment.Center
        ) {
            BepIcon(icon, null, Modifier.size(30.dp), tint = BepColors.Primary)
        }
        Spacer(Modifier.height(12.dp))
        Text(
            message,
            style = MaterialTheme.typography.bodyMedium,
            color = BepColors.TextSecondary,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}

@Composable
fun LoadingBox(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = BepColors.PrimaryContainer)
    }
}

/** Replacement for the MaterialAlertDialog + two EditText dialogs used across the old fragments. */
@Composable
fun TwoFieldDialog(
    title: String,
    firstLabel: String,
    secondLabel: String,
    confirmText: String,
    onConfirm: (first: String, second: String) -> Unit,
    onDismiss: () -> Unit,
    initialFirst: String = "",
    initialSecond: String = "",
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    header: @Composable () -> Unit = {}
) {
    var first by remember { mutableStateOf(initialFirst) }
    var second by remember { mutableStateOf(initialSecond) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                header()
                OutlinedTextField(first, { first = it }, label = { Text(firstLabel) }, singleLine = true, keyboardOptions = keyboardOptions)
                OutlinedTextField(second, { second = it }, label = { Text(secondLabel) })
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onConfirm(first, second)
                onDismiss()
            }) { Text(confirmText, color = BepColors.Primary) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy", color = BepColors.TextSecondary) }
        }
    )
}

@Composable
fun SmallIconAction(@DrawableRes icon: Int, contentDescription: String, onClick: () -> Unit, tint: Color = BepColors.TextSecondary) {
    IconButton(onClick = onClick) {
        BepIcon(icon, contentDescription, Modifier.size(22.dp), tint = tint)
    }
}
