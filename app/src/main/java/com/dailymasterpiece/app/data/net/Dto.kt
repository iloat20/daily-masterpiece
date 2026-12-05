package com.dailymasterpiece.app.data.net
import kotlinx.serialization.Serializable
@Serializable
data class ClevelandResponse( val data: List<ClevelandArtwork> = emptyList(), val info: ClevelandInfo = ClevelandInfo() )
@Serializable
data class ClevelandInfo(val total: Int = 0)
@Serializable
data class ClevelandArtwork( val id: Int = 0, val title: String = "", val tombstone: String = "", val department: String = "", val type: String = "", val technique: String = "",
    val creators: List<ClevelandCreator> = emptyList(), val images: ClevelandImages? = null )
@Serializable
data class ClevelandCreator(val description: String = "")
@Serializable
data class ClevelandImages( val web: ClevelandImage? = null, val print: ClevelandImage? = null )
@Serializable
data class ClevelandImage( val url: String = "", val width: String = "", val height: String = "" )
