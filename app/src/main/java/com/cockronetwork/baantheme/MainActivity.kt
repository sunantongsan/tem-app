package com.cockronetwork.baantheme

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.res.ResourcesCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        val list = findViewById<RecyclerView>(R.id.list)
        list.layoutManager = GridLayoutManager(this, 2)
        list.adapter = ThemeAdapter { theme ->
            startActivity(Intent(this, ThemeActivity::class.java).putExtra(ThemeActivity.EXTRA_THEME, theme.id))
        }
    }
}

class ThemeAdapter(private val onPick: (AppTheme) -> Unit) : RecyclerView.Adapter<ThemeAdapter.VH>() {
    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val frame: View = v.findViewById(R.id.frame)
        val thumb: ImageView = v.findViewById(R.id.thumb)
        val motif: ImageView = v.findViewById(R.id.motif)
        val name: TextView = v.findViewById(R.id.name)
        val desc: TextView = v.findViewById(R.id.desc)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_theme, parent, false)
        val vh = VH(v)
        val colW = (parent.width - parent.paddingLeft - parent.paddingRight) / 2
        if (colW > 0) vh.frame.layoutParams.height = (colW * 1.55f).toInt()
        return vh
    }

    override fun getItemCount() = Themes.all.size

    override fun onBindViewHolder(h: VH, pos: Int) {
        val t = Themes.all[pos]
        h.thumb.setImageResource(t.thumb)
        h.motif.setImageResource(t.motif)
        h.name.text = t.name
        h.name.typeface = ResourcesCompat.getFont(h.itemView.context, t.font)
        h.desc.text = t.desc
        h.itemView.setOnClickListener { onPick(t) }
    }
}
