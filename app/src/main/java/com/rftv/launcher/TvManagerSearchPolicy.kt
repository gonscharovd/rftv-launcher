package com.rftv.launcher
internal object TvManagerSearchPolicy {
    fun matches(label:String, packageId:String, query:String):Boolean {
        val q=query.trim().lowercase()
        return q.isEmpty() || label.lowercase().contains(q) || packageId.lowercase().contains(q)
    }
}
