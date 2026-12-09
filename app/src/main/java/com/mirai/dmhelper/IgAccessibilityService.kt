package com.mirai.dmhelper

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread

class IgAccessibilityService : AccessibilityService() {

    private lateinit var wm: WindowManager
    private lateinit var pillView: TextView
    private var panelView: LinearLayout? = null
    private val handler = Handler(Looper.getMainLooper())

    private var currentActiveId = "Unknown_ID"
    private var isRunning = false

    override fun onServiceConnected() {
        super.onServiceConnected()
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        addCompactPill()
    }

    private fun addCompactPill() {
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = 12
            y = 360
        }

        pillView = TextView(this).apply {
            text = "DM"
            setTextColor(Color.WHITE)
            textSize = 12f
            setBackgroundColor(Color.parseColor("#CC181B22"))
            setPadding(24, 14, 24, 14)
        }

        var dX = 0f
        var dY = 0f
        var downTime = 0L

        pillView.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    dX = params.x - event.rawX
                    dY = params.y - event.rawY
                    downTime = System.currentTimeMillis()
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = (dX + event.rawX).toInt().coerceAtLeast(0)
                    params.y = (event.rawY + dY).toInt().coerceAtLeast(0)
                    wm.updateViewLayout(v, params)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (System.currentTimeMillis() - downTime < 220) {
                        toggleMiniPanel()
                    }
                    true
                }
                else -> false
            }
        }

        wm.addView(pillView, params)
    }

    private fun toggleMiniPanel() {
        if (panelView != null) {
            wm.removeView(panelView)
            panelView = null
            return
        }

        detectActiveAccountId()

        val pParams = WindowManager.LayoutParams(
            680,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = 16
            y = 180
        }

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#F014171D"))
            setPadding(20, 20, 20, 20)
        }

        val idLabel = TextView(this).apply {
            text = "ID: $currentActiveId"
            setTextColor(Color.parseColor("#34D399"))
            textSize = 12.5f
        }

        val statusTv = TextView(this).apply {
            text = "Ready (10/batch)"
            setTextColor(Color.parseColor("#9CA3AF"))
            textSize = 11.5f
        }

        val btnBatch10 = Button(this).apply {
            text = "Send 10 (Search)"
            textSize = 11.5f
            setOnClickListener {
                if (!isRunning) runSearchDmBatch(statusTv, idLabel)
            }
        }

        val btnReplies = Button(this).apply {
            text = "Scan Replies + Followup"
            textSize = 11.5f
            setOnClickListener {
                if (!isRunning) runRepliesAndFollowup(statusTv, idLabel)
            }
        }

        val btnStop = Button(this).apply {
            text = "Stop / Hide"
            textSize = 11.5f
            setOnClickListener {
                isRunning = false
                toggleMiniPanel()
            }
        }

        box.addView(idLabel)
        box.addView(statusTv)
        box.addView(btnBatch10)
        box.addView(btnReplies)
        box.addView(btnStop)

        panelView = box
        wm.addView(panelView, pParams)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (event.packageName?.toString() == "com.instagram.android") {
            detectActiveAccountId()
        }
    }

    override fun onInterrupt() {}

    private fun detectActiveAccountId() {
        val root = rootInActiveWindow ?: return
        val texts = mutableListOf<String>()
        collectTexts(root, texts)
        val ignored = setOf(
            "Recent", "See all", "Filters", "Primary", "Requests",
            "General", "Messages", "Map", "Your note", "Location off"
        )
        val handleCandidate = texts.firstOrNull {
            it.matches(Regex("[a-zA-Z0-9._]{3,30}")) && !ignored.contains(it)
        }
        if (handleCandidate != null) {
            currentActiveId = handleCandidate
        }
    }

    private fun collectTexts(node: AccessibilityNodeInfo?, out: MutableList<String>) {
        if (node == null) return
        node.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { out.add(it) }
        for (i in 0 until node.childCount) {
            collectTexts(node.getChild(i), out)
        }
    }

    private fun findEditableNode(root: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (root == null) return null
        if (root.isEditable) return root
        for (i in 0 until root.childCount) {
            val found = findEditableNode(root.getChild(i))
            if (found != null) return found
        }
        return null
    }

    private fun clickNodeByText(root: AccessibilityNodeInfo?, targetLower: String): Boolean {
        if (root == null) return false
        val txt = root.text?.toString()?.trim()?.lowercase() ?: ""
        val desc = root.contentDescription?.toString()?.trim()?.lowercase() ?: ""
        if (txt == targetLower || desc == targetLower) {
            var curr: AccessibilityNodeInfo? = root
            while (curr != null) {
                if (curr.isClickable) {
                    curr.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    return true
                }
                curr = curr.parent
            }
        }
        for (i in 0 until root.childCount) {
            if (clickNodeByText(root.getChild(i), targetLower)) return true
        }
        return false
    }

    private fun setNodeText(node: AccessibilityNodeInfo, text: String) {
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    private fun runSearchDmBatch(statusTv: TextView, idLabel: TextView) {
        val prefs = getSharedPreferences("dm_prefs", Context.MODE_PRIVATE)
        val sheetUrl = prefs.getString("sheet_url", MainActivity.DEFAULT_SHEET_URL) ?: MainActivity.DEFAULT_SHEET_URL
        val tab = prefs.getString("tab", "Beauty") ?: "Beauty"
        val template = prefs.getString("dm_msg", MainActivity.DEFAULT_DM_MSG) ?: MainActivity.DEFAULT_DM_MSG

        isRunning = true
        detectActiveAccountId()
        idLabel.text = "ID: $currentActiveId"
        statusTv.text = "Fetching 10 targets..."

        thread {
            try {
                val rows = JSONObject(URL("$sheetUrl?action=getTargets&tab=$tab").readText()).getJSONArray("rows")
                val targets = mutableListOf<JSONObject>()
                for (i in 0 until rows.length()) {
                    val r = rows.getJSONObject(i)
                    if (r.optString("Contact", "").trim().equals("not found", true) &&
                        r.optString("DM Status", "").trim().isEmpty() &&
                        r.optString("Username", "").trim().isNotEmpty()
                    ) {
                        targets.add(r)
                        if (targets.size == 10) break
                    }
                }

                if (targets.isEmpty()) {
                    isRunning = false
                    handler.post { statusTv.text = "No pending targets in $tab" }
                    return@thread
                }

                processSearchQueue(targets, 0, tab, sheetUrl, template, statusTv)
            } catch (e: Exception) {
                isRunning = false
                handler.post { statusTv.text = "Err: ${e.message}" }
            }
        }
    }

    private fun processSearchQueue(
        targets: List<JSONObject>,
        idx: Int,
        tab: String,
        sheetUrl: String,
        template: String,
        statusTv: TextView
    ) {
        if (!isRunning || idx >= targets.size) {
            isRunning = false
            handler.post { statusTv.text = "10 Done! Switch ID now" }
            return
        }

        val row = targets[idx]
        val uname = row.getString("Username").trim().removePrefix("@")
        val rowNum = row.getInt("rowNum")
        val msg = template.replace("{username}", uname)

        handler.post { statusTv.text = "[${idx + 1}/${targets.size}] Search @$uname" }

        val searchBox = findEditableNode(rootInActiveWindow)
        if (searchBox != null) {
            searchBox.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            setNodeText(searchBox, uname)
        }

        handler.postDelayed({
            val clickedUser = clickNodeByText(rootInActiveWindow, uname.lowercase())
            if (!clickedUser) {
                updateSheet(sheetUrl, tab, rowNum, mapOf("DM Status" to "Message Locked", "Sent By ID" to currentActiveId))
                handler.postDelayed({ processSearchQueue(targets, idx + 1, tab, sheetUrl, template, statusTv) }, 2000)
                return@postDelayed
            }

            handler.postDelayed({
                val chatBox = findEditableNode(rootInActiveWindow)
                if (chatBox != null) {
                    chatBox.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    setNodeText(chatBox, msg)
                    handler.postDelayed({
                        val sent = clickNodeByText(rootInActiveWindow, "send")
                        val ts = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
                        val statusVal = if (sent) "Sent" else "Send Failed"
                        updateSheet(
                            sheetUrl,
                            tab,
                            rowNum,
                            mapOf("DM Status" to statusVal, "Sent By ID" to currentActiveId, "DM Sent Time" to ts)
                        )
                        performGlobalAction(GLOBAL_ACTION_BACK)
                        handler.postDelayed({ processSearchQueue(targets, idx + 1, tab, sheetUrl, template, statusTv) }, 3500)
                    }, 1000)
                } else {
                    updateSheet(sheetUrl, tab, rowNum, mapOf("DM Status" to "Send Failed", "Sent By ID" to currentActiveId))
                    performGlobalAction(GLOBAL_ACTION_BACK)
                    handler.postDelayed({ processSearchQueue(targets, idx + 1, tab, sheetUrl, template, statusTv) }, 2500)
                }
            }, 3000)
        }, 2500)
    }

    private fun runRepliesAndFollowup(statusTv: TextView, idLabel: TextView) {
        val prefs = getSharedPreferences("dm_prefs", Context.MODE_PRIVATE)
        val sheetUrl = prefs.getString("sheet_url", MainActivity.DEFAULT_SHEET_URL) ?: MainActivity.DEFAULT_SHEET_URL
        val tab = prefs.getString("tab", "Beauty") ?: "Beauty"
        val followupTpl = prefs.getString(
            "followup_msg",
            "Heyy {username}! Just bumping this up in case it got missed—would love to get your city, category, commercial rates & contact number for our upcoming Movie Campaign!"
        ) ?: ""

        isRunning = true
        detectActiveAccountId()
        idLabel.text = "ID: $currentActiveId"
        statusTv.text = "Scanning replies..."

        thread {
            try {
                val rows = JSONObject(URL("$sheetUrl?action=getTargets&tab=$tab").readText()).getJSONArray("rows")
                val sentList = mutableListOf<JSONObject>()
                for (i in 0 until rows.length()) {
                    val r = rows.getJSONObject(i)
                    if (r.optString("DM Status", "").equals("Sent", true) &&
                        r.optString("Sent By ID", "").trim() == currentActiveId
                    ) {
                        sentList.add(r)
                    }
                }
                if (sentList.isEmpty()) {
                    isRunning = false
                    handler.post { statusTv.text = "No Sent DMs for $currentActiveId" }
                    return@thread
                }
                scanNext(sentList, 0, tab, sheetUrl, followupTpl, statusTv)
            } catch (e: Exception) {
                isRunning = false
                handler.post { statusTv.text = "Err: ${e.message}" }
            }
        }
    }

    private fun scanNext(
        list: List<JSONObject>,
        idx: Int,
        tab: String,
        sheetUrl: String,
        followupTpl: String,
        statusTv: TextView
    ) {
        if (!isRunning || idx >= list.size) {
            isRunning = false
            handler.post { statusTv.text = "Replies & Followup done!" }
            return
        }

        val row = list[idx]
        val uname = row.getString("Username").trim().removePrefix("@")
        val rowNum = row.getInt("rowNum")
        val alreadyFollowedUp = row.optString("Followup Status", "").trim() == "Sent"

        handler.post { statusTv.text = "Reply [${idx + 1}/${list.size}] @$uname" }

        val searchBox = findEditableNode(rootInActiveWindow)
        if (searchBox != null) {
            searchBox.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            setNodeText(searchBox, uname)
        }

        handler.postDelayed({
            clickNodeByText(rootInActiveWindow, uname.lowercase())
            handler.postDelayed({
                val msgs = mutableListOf<String>()
                collectTexts(rootInActiveWindow, msgs)
                val joined = msgs.joinToString("\n")

                val collab = Regex("collab\s*[-:]?\s*([0-9.,]+\s*k?)", RegexOption.IGNORE_CASE).find(joined)?.groupValues?.get(1) ?: ""
                val nonCollab = Regex("non\s*collab\s*[-:]?\s*([0-9.,]+\s*k?)", RegexOption.IGNORE_CASE).find(joined)?.groupValues?.get(1) ?: ""
                val adRights = Regex("ad\s*rights\s*[-:]?\s*([^\n]+)", RegexOption.IGNORE_CASE).find(joined)?.groupValues?.get(1) ?: ""
                val phone = Regex("(?:\+?91[\s-]?)?0?([6-9]\d{4}[\s-]?\d{5})").find(joined)?.groupValues?.get(1)?.replace(" ", "") ?: ""

                if (collab.isNotEmpty() || nonCollab.isNotEmpty() || phone.isNotEmpty() || joined.contains("City", true)) {
                    val fields = mutableMapOf(
                        "DM Status" to "Replied",
                        "Reply Text" to joined.take(450),
                        "Collab Rate" to collab,
                        "Non-Collab Rate" to nonCollab,
                        "Ad Rights" to adRights,
                        "Extracted Contact" to phone
                    )
                    if (phone.isNotEmpty()) fields["Contact"] = phone
                    updateSheet(sheetUrl, tab, rowNum, fields)
                } else if (!alreadyFollowedUp) {
                    val box = findEditableNode(rootInActiveWindow)
                    if (box != null) {
                        setNodeText(box, followupTpl.replace("{username}", uname))
                        handler.postDelayed({
                            val sent = clickNodeByText(rootInActiveWindow, "send")
                            if (sent) {
                                updateSheet(sheetUrl, tab, rowNum, mapOf("Followup Status" to "Sent"))
                            }
                        }, 800)
                    }
                }

                performGlobalAction(GLOBAL_ACTION_BACK)
                handler.postDelayed({ scanNext(list, idx + 1, tab, sheetUrl, followupTpl, statusTv) }, 3500)
            }, 3000)
        }, 2500)
    }

    private fun updateSheet(sheetUrl: String, tab: String, rowNum: Int, fields: Map<String, String>) {
        thread {
            try {
                val payload = JSONObject().apply {
                    put("tab", tab)
                    put("updates", JSONArray().apply {
                        put(JSONObject().apply {
                            put("rowNum", rowNum)
                            put("fields", JSONObject(fields))
                        })
                    })
                }
                val conn = (URL(sheetUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                }
                conn.outputStream.use { it.write(payload.toString().toByteArray()) }
                conn.inputStream.close()
            } catch (_: Exception) {
            }
        }
    }
}
