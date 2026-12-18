package com.amir.e2eeandroid

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.*
import org.json.JSONObject

class MainActivity : Activity() {
    private lateinit var identity: CryptoIdentity
    private lateinit var relay: RelayClient
    private lateinit var logView: TextView
    private lateinit var hostInput: EditText
    private lateinit var portInput: EditText
    private lateinit var usernameInput: EditText
    private lateinit var targetIdInput: EditText
    private lateinit var messageInput: EditText
    private lateinit var groupNameInput: EditText
    private lateinit var groupMembersInput: EditText
    private lateinit var groupIdInput: EditText
    private val onlineUsers = linkedMapOf<String, JSONObject>()
    private val groups = linkedMapOf<String, JSONObject>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        identity = CryptoIdentity(this)
        relay = RelayClient(::handleEvent) { status -> runOnUiThread { append(status) } }
        buildUi()
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22, 18, 22, 18)
        }
        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        content.addView(label("E2EE Messenger • Android"))
        content.addView(label("Your stable ID: ${identity.userId}"))
        content.addView(label("Public key: ${identity.publicKeyBase64().take(24)}…"))

        hostInput = field("Laptop IP address", "192.168.1.100")
        portInput = field("Port", "5000")
        usernameInput = field("Username", "android_user")
        content.addView(hostInput); content.addView(portInput); content.addView(usernameInput)
        content.addView(action("Connect to Python relay") {
            val port = portInput.text.toString().toIntOrNull() ?: 5000
            relay.connect(hostInput.text.toString(), port, usernameInput.text.toString(),
                identity.userId, identity.publicKeyBase64())
        })
        content.addView(action("Disconnect") { relay.close() })

        content.addView(label("Online users"))
        content.addView(action("Refresh users") { relay.sendAsync(JSONObject().put("type", "LIST")) })

        content.addView(label("Private encrypted message"))
        targetIdInput = field("Recipient user ID", "")
        messageInput = field("Message", "")
        content.addView(targetIdInput); content.addView(messageInput)
        content.addView(action("Send private message") { sendPrivate() })

        content.addView(label("Group chat"))
        groupNameInput = field("New group name", "Study group")
        groupMembersInput = field("Other member IDs (comma separated)", "")
        groupIdInput = field("Group ID", "")
        content.addView(groupNameInput); content.addView(groupMembersInput)
        content.addView(action("Create group") { createGroup() })
        content.addView(groupIdInput)
        content.addView(action("List my groups") { relay.sendAsync(JSONObject().put("type", "GROUP_LIST")) })
        content.addView(action("Send encrypted group message") { sendGroup() })

        content.addView(label("Activity / messages"))
        logView = TextView(this).apply {
            textSize = 14f
            setTextIsSelectable(true)
            setPadding(8, 8, 8, 24)
        }
        content.addView(logView)
        setContentView(root)
    }

    private fun field(hintText: String, value: String): EditText =
        EditText(this).apply { hint = hintText; setText(value); singleLine = hintText != "Message" }

    private fun label(text: String) = TextView(this).apply {
        this.text = text; textSize = 16f; setPadding(0, 14, 0, 6)
    }

    private fun action(text: String, click: () -> Unit) = Button(this).apply {
        this.text = text
        setOnClickListener { try { click() } catch (e: Exception) { append("Error: ${e.message}") } }
    }

    private fun append(text: String) {
        if (!::logView.isInitialized) return
        logView.append(text + "\n")
    }

    private fun handleEvent(event: JSONObject) {
        runOnUiThread {
            when (event.optString("type")) {
                "USER_LIST" -> {
                    onlineUsers.clear()
                    val users = event.optJSONObject("users") ?: JSONObject()
                    val keys = users.keys()
                    while (keys.hasNext()) {
                        val id = keys.next()
                        onlineUsers[id] = users.getJSONObject(id)
                    }
                    append("Online users (${onlineUsers.size}):")
                    onlineUsers.forEach { (id, info) -> append("• ${info.optString("username")} — $id") }
                }
                "MESSAGE", "PUBLIC_MESSAGE", "GROUP_MESSAGE" -> {
                    val sender = event.optString("sender", "unknown")
                    try { append("[$sender] ${identity.open(event.getString("ciphertext"))}") }
                    catch (e: Exception) { append("Encrypted message from $sender could not be opened: ${e.message}") }
                }
                "GROUP_CREATED" -> {
                    val group = event.optJSONObject("group") ?: return@runOnUiThread
                    groups[group.optString("group_id")] = group
                    groupIdInput.setText(group.optString("group_id"))
                    append("Group created: ${group.optString("name")} / ${group.optString("group_id")}")
                }
                "GROUP_LIST" -> {
                    groups.clear()
                    val list = event.optJSONArray("groups")
                    if (list != null) for (i in 0 until list.length()) {
                        val group = list.getJSONObject(i)
                        groups[group.optString("group_id")] = group
                        append("Group: ${group.optString("name")} — ${group.optString("group_id")}")
                    }
                }
                "INFO", "ERROR", "YOUR_ID" -> append("${event.optString("type")}: ${event.optString("message", event.optString("user_id"))}")
                else -> append(event.toString())
            }
        }
    }

    private fun sendPrivate() {
        val id = targetIdInput.text.toString().trim()
        val user = onlineUsers[id] ?: throw IllegalArgumentException("User ID is not in the latest online list")
        val cipher = identity.seal(messageInput.text.toString(), user.getString("public_key"))
        relay.sendAsync(JSONObject().put("type", "SEND").put("recipient_id", id).put("ciphertext", cipher))
        messageInput.text.clear()
    }

    private fun createGroup() {
        val ids = groupMembersInput.text.toString().split(",").map { it.trim() }.filter { it.isNotEmpty() }
        relay.sendAsync(JSONObject().put("type", "GROUP_CREATE")
            .put("name", groupNameInput.text.toString().trim())
            .put("member_ids", org.json.JSONArray(ids)))
    }

    private fun sendGroup() {
        val gid = groupIdInput.text.toString().trim()
        val group = groups[gid] ?: throw IllegalArgumentException("Load or create a group first")
        val members = group.optJSONArray("members") ?: throw IllegalArgumentException("Group member list missing")
        val packages = JSONObject()
        for (i in 0 until members.length()) {
            val uid = members.getString(i)
            val member = onlineUsers[uid]
            if (uid == identity.userId) {
                packages.put(uid, identity.seal(messageInput.text.toString(), identity.publicKeyBase64()))
            } else {
                val publicKey = member?.optString("public_key").orEmpty()
                require(publicKey.isNotBlank()) { "Group member $uid is offline or has no public key" }
                packages.put(uid, identity.seal(messageInput.text.toString(), publicKey))
            }
        }
        relay.sendAsync(JSONObject().put("type", "GROUP_SEND").put("group_id", gid)
            .put("message_length", messageInput.text.toString().length).put("encrypted_for", packages))
        messageInput.text.clear()
    }

    override fun onDestroy() {
        relay.close()
        super.onDestroy()
    }
}
