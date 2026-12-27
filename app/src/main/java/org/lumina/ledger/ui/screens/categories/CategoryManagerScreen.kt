package org.lumina.ledger.ui.screens.categories

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.lumina.ledger.data.repository.LedgerRepository
import org.lumina.ledger.model.CategoryItem
import org.lumina.ledger.model.TransactionType
import org.lumina.ledger.ui.components.CATEGORY_ICON_OPTIONS
import org.lumina.ledger.ui.components.getCategoryIcon
import org.lumina.ledger.ui.components.parseColor
import org.lumina.ledger.ui.theme.LuminaExpense

private val CATEGORY_COLOR_PALETTE = listOf(
    "#F59E0B",
    "#10B981",
    "#EC4899",
    "#3B82F6",
    "#8B5CF6",
    "#6366F1",
    "#0EA5E9",
    "#F97316",
    "#E11D48",
    "#14B8A6",
    "#64748B"
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CategoryManagerScreen(
    repository: LedgerRepository,
    initialType: TransactionType = TransactionType.EXPENSE,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val allCategories by repository.categories.collectAsStateWithLifecycle()

    var selectedType by remember {
        mutableStateOf(
            if (initialType == TransactionType.INCOME) TransactionType.INCOME else TransactionType.EXPENSE
        )
    }

    val typeCategories = remember(allCategories, selectedType) {
        allCategories.filter { it.type == selectedType }
    }
    val primaryCategories = remember(typeCategories) {
        typeCategories.filter { it.parentId == null }
    }
    val subcategoriesByParent = remember(typeCategories) {
        typeCategories.filter { it.parentId != null }.groupBy { it.parentId!! }
    }

    var showEditorDialog by remember { mutableStateOf(false) }
    var editingCategory by remember { mutableStateOf<CategoryItem?>(null) }
    var draftParentId by remember { mutableStateOf<Long?>(null) }
    var categoryToDelete by remember { mutableStateOf<CategoryItem?>(null) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "分类管理",
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "返回"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingCategory = null
                    draftParentId = null
                    showEditorDialog = true
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = CircleShape
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "新增一级分类"
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val typeOptions = listOf(
                TransactionType.EXPENSE to "支出分类",
                TransactionType.INCOME to "收入分类"
            )
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                typeOptions.forEachIndexed { index, (type, label) ->
                    val isSel = selectedType == type
                    SegmentedButton(
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = typeOptions.size),
                        onClick = { selectedType = type },
                        selected = isSel,
                        label = {
                            Text(
                                text = label,
                                fontSize = 13.sp,
                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(primaryCategories, key = { it.id }) { primary ->
                    val subs = subcategoriesByParent[primary.id].orEmpty()
                    val primaryColor = parseColor(primary.colorHex)

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(primaryColor.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = getCategoryIcon(primary.iconName),
                                        contentDescription = primary.name,
                                        tint = primaryColor,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = primary.name,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${subs.size} 个二级分类",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                IconButton(
                                    onClick = {
                                        editingCategory = primary
                                        draftParentId = null
                                        showEditorDialog = true
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = "编辑一级分类",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }

                                if (primaryCategories.size > 1) {
                                    IconButton(
                                        onClick = { categoryToDelete = primary },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteOutline,
                                            contentDescription = "删除一级分类",
                                            tint = LuminaExpense,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }

                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                subs.forEach { sub ->
                                    val subColor = parseColor(sub.colorHex)
                                    AssistChip(
                                        onClick = {
                                            editingCategory = sub
                                            draftParentId = sub.parentId
                                            showEditorDialog = true
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = getCategoryIcon(sub.iconName),
                                                contentDescription = null,
                                                tint = subColor,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        },
                                        label = { Text(sub.name, fontSize = 12.sp) },
                                        colors = AssistChipDefaults.assistChipColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                        ),
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                }

                                AssistChip(
                                    onClick = {
                                        editingCategory = null
                                        draftParentId = primary.id
                                        showEditorDialog = true
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Add,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = "添加二级",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    },
                                    shape = RoundedCornerShape(10.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditorDialog) {
        CategoryEditorDialog(
            type = selectedType,
            primaryCategories = primaryCategories,
            editingCategory = editingCategory,
            initialParentId = draftParentId,
            canDelete = editingCategory != null && (editingCategory!!.parentId != null || primaryCategories.size > 1),
            onDismiss = {
                showEditorDialog = false
                editingCategory = null
            },
            onSave = { name, iconName, colorHex, parentId ->
                val target = editingCategory
                if (target != null) {
                    repository.updateCategory(
                        target.copy(
                            name = name,
                            iconName = iconName,
                            colorHex = colorHex,
                            parentId = parentId
                        )
                    )
                    Toast.makeText(context, "已更新分类「$name」", Toast.LENGTH_SHORT).show()
                } else {
                    repository.addCategory(
                        name = name,
                        type = selectedType,
                        iconName = iconName,
                        colorHex = colorHex,
                        parentId = parentId
                    )
                    Toast.makeText(context, "已新增分类「$name」", Toast.LENGTH_SHORT).show()
                }
                showEditorDialog = false
                editingCategory = null
            },
            onRequestDelete = {
                categoryToDelete = editingCategory
                showEditorDialog = false
                editingCategory = null
            }
        )
    }

    if (categoryToDelete != null) {
        val target = categoryToDelete!!
        val isPrimary = target.parentId == null
        AlertDialog(
            onDismissRequest = { categoryToDelete = null },
            title = { Text("删除分类") },
            text = {
                Text(
                    if (isPrimary) {
                        "确定删除一级分类「${target.name}」吗？其下二级分类也会移除，原有账单将自动归入保留的同类型分类。"
                    } else {
                        "确定删除二级分类「${target.name}」吗？原有账单将自动归入所属一级分类。"
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        repository.deleteCategory(target.id)
                        Toast.makeText(context, "已删除「${target.name}」", Toast.LENGTH_SHORT).show()
                        categoryToDelete = null
                    }
                ) {
                    Text("删除", color = LuminaExpense)
                }
            },
            dismissButton = {
                TextButton(onClick = { categoryToDelete = null }) {
                    Text("取消")
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryEditorDialog(
    type: TransactionType,
    primaryCategories: List<CategoryItem>,
    editingCategory: CategoryItem?,
    initialParentId: Long?,
    canDelete: Boolean,
    onDismiss: () -> Unit,
    onSave: (name: String, iconName: String, colorHex: String, parentId: Long?) -> Unit,
    onRequestDelete: () -> Unit
) {
    val context = LocalContext.current
    val isEditing = editingCategory != null
    val initialParent = (editingCategory?.parentId ?: initialParentId)?.let { pid ->
        primaryCategories.find { it.id == pid }
    }

    var nameInput by remember { mutableStateOf(editingCategory?.name ?: "") }
    var selectedIcon by remember {
        mutableStateOf(
            editingCategory?.iconName
                ?: initialParent?.iconName
                ?: if (type == TransactionType.EXPENSE) "restaurant" else "account_balance_wallet"
        )
    }
    var selectedColor by remember {
        mutableStateOf(
            editingCategory?.colorHex
                ?: initialParent?.colorHex
                ?: CATEGORY_COLOR_PALETTE.first()
        )
    }
    var selectedParentId by remember {
        mutableStateOf(editingCategory?.parentId ?: initialParentId)
    }

    val availableParents = remember(primaryCategories, editingCategory) {
        if (editingCategory != null && editingCategory.parentId == null) {
            emptyList()
        } else {
            primaryCategories.filter { it.id != editingCategory?.id }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = when {
                    isEditing && selectedParentId != null -> "编辑二级分类"
                    isEditing -> "编辑一级分类"
                    selectedParentId != null -> "新增二级分类"
                    else -> "新增一级分类"
                }
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text("分类名称") },
                    placeholder = { Text("例如: 咖啡奶茶 / 宠物美容") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (availableParents.isNotEmpty()) {
                    Text(
                        text = "所属一级分类",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = selectedParentId == null,
                            onClick = { selectedParentId = null },
                            label = { Text("无 (一级分类)", fontSize = 11.sp) }
                        )
                        availableParents.forEach { parent ->
                            FilterChip(
                                selected = selectedParentId == parent.id,
                                onClick = {
                                    selectedParentId = parent.id
                                    if (!isEditing) {
                                        selectedColor = parent.colorHex
                                    }
                                },
                                label = { Text(parent.name, fontSize = 11.sp) }
                            )
                        }
                    }
                }

                Text(
                    text = "选择图标",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val accentColor = parseColor(selectedColor)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CATEGORY_ICON_OPTIONS.forEach { option ->
                        val isSel = option.key == selectedIcon
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isSel) accentColor.copy(alpha = 0.24f)
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                )
                                .border(
                                    width = if (isSel) 2.dp else 0.dp,
                                    color = if (isSel) accentColor else Color.Transparent,
                                    shape = CircleShape
                                )
                                .clickable { selectedIcon = option.key },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = option.icon,
                                contentDescription = option.label,
                                tint = if (isSel) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }

                Text(
                    text = "图标颜色",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CATEGORY_COLOR_PALETTE.forEach { hex ->
                        val c = parseColor(hex)
                        val isSel = hex.equals(selectedColor, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(c)
                                .border(
                                    width = if (isSel) 2.5.dp else 0.dp,
                                    color = if (isSel) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                    shape = CircleShape
                                )
                                .clickable { selectedColor = hex }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (canDelete) {
                    TextButton(onClick = onRequestDelete) {
                        Text("删除", color = LuminaExpense)
                    }
                }
                TextButton(
                    onClick = {
                        val trimmed = nameInput.trim()
                        if (trimmed.isEmpty()) {
                            Toast.makeText(context, "请输入分类名称", Toast.LENGTH_SHORT).show()
                            return@TextButton
                        }
                        onSave(trimmed, selectedIcon, selectedColor, selectedParentId)
                    }
                ) {
                    Text("保存", fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}
