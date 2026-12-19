package com.bmtd.rclaptimer

import android.app.AlertDialog
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import com.bmtd.rclaptimer.core.data.FamilyCompetitionDb
import com.bmtd.rclaptimer.core.model.FamilyMember
import java.util.UUID

/**
 * Family member registry for the APP DOS MAZURS competition platform.
 * All records are stored locally using FamilyCompetitionDb.
 */
class FamilyMembersActivity : AppCompatActivity() {
    private lateinit var db: FamilyCompetitionDb
    private lateinit var list: LinearLayout
    private lateinit var count: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        db = FamilyCompetitionDb(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(16))
            setBackgroundColor(0xFF090B10.toInt())
        }
        val title = TextView(this).apply {
            text = "MEMBROS DA FAMÍLIA"
            textSize = 22f
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(8))
        }
        count = TextView(this).apply {
            textSize = 14f
            setTextColor(0xFFAAB2C0.toInt())
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(12))
        }
        val add = Button(this).apply {
            text = "＋  ADICIONAR MEMBRO"
            setOnClickListener { showAddMemberDialog() }
        }
        val scroll = ScrollView(this)
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(list)
        val back = Button(this).apply {
            text = "VOLTAR"
            setOnClickListener { finish() }
        }
        root.addView(title)
        root.addView(count)
        root.addView(add)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(back)
        setContentView(root)
        refreshMembers()
    }

    private fun showAddMemberDialog() {
        val input = EditText(this).apply {
            hint = "Nome do participante"
            inputType = android.text.InputType.TYPE_CLASS_TEXT or
                android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS
            setSingleLine(true)
        }
        AlertDialog.Builder(this)
            .setTitle("Novo membro")
            .setMessage("Informe o nome para cadastrar na família.")
            .setView(input)
            .setNegativeButton("CANCELAR", null)
            .setPositiveButton("CADASTRAR") { _, _ ->
                val name = input.text.toString().trim()
                if (name.isBlank()) {
                    Toast.makeText(this, "Digite um nome válido.", Toast.LENGTH_SHORT).show()
                } else {
                    val member = FamilyMember(
                        id = UUID.randomUUID().toString(),
                        displayName = name,
                        avatarUri = null,
                        isActive = true,
                        createdAtEpochMillis = System.currentTimeMillis()
                    )
                    db.saveFamilyMember(member)
                    refreshMembers()
                }
            }
            .show()
    }

    private fun refreshMembers() {
        val members = db.getFamilyMembers()
        val active = members.count { it.isActive }
        count.text = "${active} ativo(s) • ${members.size} cadastrado(s)"
        list.removeAllViews()

        if (members.isEmpty()) {
            val empty = TextView(this).apply {
                text = "Ainda não há membros cadastrados.\nAdicione os participantes da família para começar."
                textSize = 16f
                setTextColor(0xFFAAB2C0.toInt())
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(32), dp(12), dp(32))
            }
            list.addView(empty)
            return
        }

        members.forEach { member ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(10), dp(8), dp(6), dp(8))
                setBackgroundColor(0xFF151A23.toInt())
            }
            val avatar = TextView(this).apply {
                text = member.displayName.trim().take(1).uppercase()
                textSize = 20f
                setTextColor(0xFFFFFFFF.toInt())
                gravity = Gravity.CENTER
                setBackgroundColor(0xFFFF5A36.toInt())
                layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
            }
            val details = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), 0, dp(4), 0)
            }
            val name = TextView(this).apply {
                text = member.displayName
                textSize = 17f
                setTextColor(0xFFFFFFFF.toInt())
            }
            val state = TextView(this).apply {
                text = if (member.isActive) "Participante ativo" else "Inativo • não participa de novas partidas"
                textSize = 12f
                setTextColor(if (member.isActive) 0xFF66D9A5.toInt() else 0xFFAAB2C0.toInt())
            }
            details.addView(name)
            details.addView(state)
            row.addView(avatar)
            row.addView(details, LinearLayout.LayoutParams(0, -2, 1f))
            val toggle = Button(this).apply {
                text = if (member.isActive) "DESATIVAR" else "ATIVAR"
                textSize = 10f
                setOnClickListener {
                    db.setFamilyMemberActive(member.id, !member.isActive)
                    refreshMembers()
                }
            }
            row.addView(toggle)
            list.addView(row, LinearLayout.LayoutParams(-1, -2).apply {
                bottomMargin = dp(8)
            })
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        super.onDestroy()
        db.close()
    }
}
