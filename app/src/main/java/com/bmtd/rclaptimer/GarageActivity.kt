package com.bmtd.rclaptimer

import android.app.Activity
import android.content.ContentValues
import android.content.Intent
import android.database.sqlite.SQLiteOpenHelper
import android.database.sqlite.SQLiteDatabase
import android.os.Bundle
import android.widget.*
import androidx.appcompat.app.AppCompatActivity

class GarageDb(context: android.content.Context) : SQLiteOpenHelper(context, "rc_garage.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE cars (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, color TEXT NOT NULL, photos TEXT NOT NULL)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}
    fun addCar(name:String,color:String,photos:List<String>) {
        val values=ContentValues().apply { put("name",name); put("color",color); put("photos",photos.joinToString("\n")) }
        writableDatabase.insert("cars",null,values)
    }
    fun getCars():List<String> {
        val result=mutableListOf<String>()
        readableDatabase.rawQuery("SELECT name,color,photos FROM cars ORDER BY id DESC",null).use { c ->
            while(c.moveToNext()) result.add("${c.getString(0)} • ${c.getString(1)} • ${c.getString(2).lines().size} foto(s)")
        }
        return result
    }
}

class GarageActivity : AppCompatActivity() {
    private lateinit var db:GarageDb
    private lateinit var nameInput:EditText
    private lateinit var colorSpinner:Spinner
    private lateinit var photosText:TextView
    private lateinit var carAdapter:ArrayAdapter<String>
    private val carItems=mutableListOf<String>()
    private val photoUris=mutableListOf<String>()
    private val palette=listOf("Vermelho","Azul","Verde","Amarelo","Laranja","Roxo","Branco","Preto","Outra")
    private val pickPhotos=2

    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        db=GarageDb(this)
        val root=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(24,24,24,24); setBackgroundColor(android.graphics.Color.rgb(9,11,16)) }
        fun label(text:String)=TextView(this).apply { this.text=text; textSize=16f; setTextColor(android.graphics.Color.WHITE); setPadding(0,12,0,8) }
        root.addView(label("GARAGEM • CADASTRO VISUAL"))
        nameInput=EditText(this).apply { hint="Nome do carrinho"; setSingleLine(); setTextColor(-1); setHintTextColor(0xffaab2c0.toInt()) }
        root.addView(nameInput)
        root.addView(label("Cor destaque"))
        colorSpinner=Spinner(this).apply { adapter=ArrayAdapter(this@GarageActivity,android.R.layout.simple_spinner_dropdown_item,palette) }
        root.addView(colorSpinner)
        val pick=Button(this).apply { text="ADICIONAR FOTOS (VÁRIOS ÂNGULOS)" }
        root.addView(pick)
        photosText=label("Nenhuma foto selecionada")
        root.addView(photosText)
        pick.setOnClickListener {
            val intent=Intent(Intent.ACTION_OPEN_DOCUMENT).apply { type="image/*"; putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true); addCategory(Intent.CATEGORY_OPENABLE) }
            startActivityForResult(intent,pickPhotos)
        }
        val save=Button(this).apply { text="SALVAR CARRINHO" }
        root.addView(save)
        root.addView(label("CARRINHOS CADASTRADOS"))
        val list=ListView(this)
        root.addView(list,LinearLayout.LayoutParams(-1,0,1f))
        carItems.addAll(db.getCars())
        carAdapter=ArrayAdapter(this,android.R.layout.simple_list_item_1,carItems)
        list.adapter=carAdapter
        save.setOnClickListener {
            val name=nameInput.text.toString().trim()
            if(name.isEmpty()) { nameInput.error="Informe um nome"; return@setOnClickListener }
            if(photoUris.isEmpty()) { Toast.makeText(this,"Selecione pelo menos uma foto",Toast.LENGTH_SHORT).show(); return@setOnClickListener }
            db.addCar(name,palette[colorSpinner.selectedItemPosition],photoUris)
            photoUris.clear(); nameInput.text.clear(); photosText.text="Cadastro salvo. Fotos: 0"
            refreshList()
            Toast.makeText(this,"Carrinho cadastrado!",Toast.LENGTH_SHORT).show()
        }
        setContentView(root)
    }
    private fun refreshList() {
        carItems.clear()
        carItems.addAll(db.getCars())
        carAdapter.notifyDataSetChanged()
    }
    override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?) {
        super.onActivityResult(requestCode,resultCode,data)
        if(requestCode==pickPhotos && resultCode==Activity.RESULT_OK && data!=null) {
            data.clipData?.let { clip -> for(i in 0 until clip.itemCount) {
                val uri=clip.getItemAt(i).uri
                try { contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch(_:Exception) {}
                if(uri.toString() !in photoUris) photoUris.add(uri.toString())
            }} ?: data.data?.let { uri ->
                try { contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch(_:Exception) {}
                if(uri.toString() !in photoUris) photoUris.add(uri.toString())
            }
            photosText.text="${photoUris.size} foto(s) selecionada(s)"
        }
    }
}