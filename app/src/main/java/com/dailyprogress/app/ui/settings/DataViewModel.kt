package com.dailyprogress.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dailyprogress.app.domain.usecase.settings.BackupUseCases
import com.dailyprogress.app.domain.usecase.settings.ImportResult
import com.dailyprogress.app.domain.usecase.workspace.ExportWorkspace
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.InputStream
import java.io.OutputStream
import kotlin.coroutines.cancellation.CancellationException

/** 数据页顶上的那条提示。failed 的是红字，另外的是绿字 */
enum class DataMessage(val text: String, val failed: Boolean) {
    EXPORTED("已导出", false),
    UNRECOGNISED("文件无法识别", true),
    IMPORTED("导入完成", false),
    IMPORT_FAILED("导入没有完成，原来的数据没有变，请重试", true),
}

data class DataUiState(
    val message: DataMessage? = null,
    val confirmImport: Boolean = false,       // 选好了文件，在问“导入数据？”
    val busy: Boolean = false,                // 正在导入
)

class DataViewModel(
    private val backups: BackupUseCases,
    private val workspace: ExportWorkspace,
) : ViewModel() {
    private val _uiState = MutableStateFlow(DataUiState())
    val uiState: StateFlow<DataUiState> = _uiState

    fun messageShown() = _uiState.update { it.copy(message = null) }

    /** 文件写完了才说“已导出”（写不出去的时候文件那边的函数什么都不做，这里也不说） */
    fun exported() = _uiState.update { it.copy(message = DataMessage.EXPORTED) }

    /** 把全部数据写进这个流。写不出去抛 IOException，交给调用的一方 */
    suspend fun exportJsonTo(out: OutputStream) {
        _uiState.update { it.copy(message = null) }
        backups.exportJson(out)
    }

    /** 把整个工作区写成一个 ZIP。写不出去抛 IOException，交给调用的一方 */
    suspend fun exportMarkdownTo(out: OutputStream) {
        _uiState.update { it.copy(message = null) }
        workspace.writeZip(out)
    }

    fun requestImport() = _uiState.update { it.copy(confirmImport = true) }
    fun cancelImport() = _uiState.update { it.copy(confirmImport = false) }

    /**
     * 文件选好了、也确认过了：读进来换掉全部数据。
     * [open] 打开那个文件；打不开算没完成。读文件和写数据库期间别的事先不能做。
     */
    fun importFrom(open: () -> InputStream?) {
        if (_uiState.value.busy) return
        _uiState.update { it.copy(confirmImport = false, busy = true, message = null) }
        viewModelScope.launch {
            val result = try {
                open()?.use { backups.importJson(it) } ?: ImportResult.FAILED
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                ImportResult.FAILED
            }
            _uiState.update {
                it.copy(
                    busy = false,
                    message = when (result) {
                        ImportResult.DONE -> DataMessage.IMPORTED
                        ImportResult.UNRECOGNISED -> DataMessage.UNRECOGNISED
                        ImportResult.FAILED -> DataMessage.IMPORT_FAILED
                    },
                )
            }
        }
    }
}
