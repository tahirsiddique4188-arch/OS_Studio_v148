package com.osstudio.tahir.data

import android.content.Context
import com.osstudio.tahir.model.AgentChatMessage
import com.osstudio.tahir.model.AgentFilePatch
import com.osstudio.tahir.model.ChatSession
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class ChatSessionStore(context: Context) {
    private val file = File(context.filesDir, "os_studio_chat_sessions_v5.json")

    fun loadAll(): List<ChatSession> {
        if (!file.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(file.readText())
            buildList {
                for (i in 0 until arr.length()) {
                    val s = arr.getJSONObject(i)
                    val msgsArr = s.optJSONArray("messages") ?: JSONArray()
                    val msgs = buildList {
                        for (j in 0 until msgsArr.length()) {
                            val m = msgsArr.getJSONObject(j)
                            val pArr = m.optJSONArray("patches") ?: JSONArray()
                            val patches = buildList {
                                for (k in 0 until pArr.length()) {
                                    val po = pArr.getJSONObject(k)
                                    add(AgentFilePatch(po.getString("path"), po.getString("content")))
                                }
                            }
                            add(
                                AgentChatMessage(
                                    isUser = m.getBoolean("isUser"),
                                    text = m.getString("text"),
                                    patches = patches,
                                    builtApkName = m.optString("builtApkName").ifBlank { null }
                                )
                            )
                        }
                    }
                    add(ChatSession(s.getString("id"), s.getString("title"), s.optString("updatedAt", ""), msgs))
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveAll(sessions: List<ChatSession>) {
        runCatching {
            val arr = JSONArray()
            sessions.take(30).forEach { s ->
                val msgsArr = JSONArray()
                s.messages.takeLast(40).forEach { m ->
                    val pArr = JSONArray()
                    m.patches.forEach { p ->
                        pArr.put(JSONObject().put("path", p.relativePath).put("content", p.content))
                    }
                    msgsArr.put(
                        JSONObject()
                            .put("isUser", m.isUser)
                            .put("text", m.text)
                            .put("patches", pArr)
                            .put("builtApkName", m.builtApkName.orEmpty())
                    )
                }
                arr.put(
                    JSONObject()
                        .put("id", s.id)
                        .put("title", s.title)
                        .put("updatedAt", s.updatedAt)
                        .put("messages", msgsArr)
                )
            }
            file.writeText(arr.toString())
        }
    }
}
