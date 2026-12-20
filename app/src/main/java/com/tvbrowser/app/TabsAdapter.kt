package com.tvbrowser.app

import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class TabsAdapter(
    private val tabs: List<TabItem>,
    private val getActiveIndex: () -> Int,
    private val onTabSelected: (Int) -> Unit,
    private val onTabMenu: (Int) -> Unit
) : RecyclerView.Adapter<TabsAdapter.TabViewHolder>() {

    inner class TabViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val cardContainer: LinearLayout = itemView.findViewById(R.id.tabCardContainer)
        val txtTitle: TextView = itemView.findViewById(R.id.txtTabTitle)
        val txtUrl: TextView = itemView.findViewById(R.id.txtTabUrl)
        val imgPreview: ImageView = itemView.findViewById(R.id.imgTabPreview)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TabViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_tab_card, parent, false)
        return TabViewHolder(view)
    }

    override fun onBindViewHolder(holder: TabViewHolder, position: Int) {
        val tab = tabs[position]
        val isActive = position == getActiveIndex()

        holder.txtTitle.text = tab.title.ifBlank { "Nueva pestaña" }
        holder.txtUrl.text = tab.url

        if (tab.preview != null) {
            holder.imgPreview.setImageBitmap(tab.preview)
            holder.imgPreview.scaleType = ImageView.ScaleType.CENTER_CROP
        } else {
            holder.imgPreview.setImageResource(R.drawable.ic_launcher)
            holder.imgPreview.scaleType = ImageView.ScaleType.CENTER_INSIDE
        }

        holder.cardContainer.setBackgroundResource(
            if (isActive) R.drawable.tab_card_active_bg else R.drawable.tab_card_bg
        )
        holder.txtTitle.setTextColor(if (isActive) Color.parseColor("#60A5FA") else Color.WHITE)

        // OK: abrir la pestaña
        holder.cardContainer.setOnClickListener {
            val idx = holder.bindingAdapterPosition
            if (idx != RecyclerView.NO_POSITION) onTabSelected(idx)
        }

        // OK mantenido: menú con más opciones (abrir, cerrar, cerrar las demás)
        holder.cardContainer.isLongClickable = true
        holder.cardContainer.setOnLongClickListener {
            val idx = holder.bindingAdapterPosition
            if (idx != RecyclerView.NO_POSITION) {
                onTabMenu(idx)
                true
            } else {
                false
            }
        }
    }

    override fun getItemCount(): Int = tabs.size
}
