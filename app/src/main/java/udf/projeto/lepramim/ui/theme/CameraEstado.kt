package udf.projeto.lepramim.ui.theme

sealed interface CameraEstado
{
    data object Carregando : CameraEstado
    data object Pronto : CameraEstado
    data class Erro(val message: String) : CameraEstado
}