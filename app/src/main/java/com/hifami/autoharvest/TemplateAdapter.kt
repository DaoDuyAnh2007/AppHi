package com.hifami.autoharvest

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.materialswitch.MaterialSwitch

class TemplateAdapter(
    private val onToggle: (TemplateItem, Boolean) -> Unit,
    private val onDelete: (TemplateItem) -> Unit
) : RecyclerView.Adapter<TemplateAdapter.ViewHolder>() {

    private val items = mutableListOf<TemplateItem>()

    fun submitList(newItems: List<TemplateItem>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_template, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        val context = holder.itemView.context

        holder.tvName.text = item.name
        holder.tvMeta.text = "${item.width}x${item.height} px"
        holder.ivThumb.setImageBitmap(TemplateStore.loadBitmap(context, item))

        holder.switchEnabled.setOnCheckedChangeListener(null)
        holder.switchEnabled.isChecked = item.enabled
        holder.switchEnabled.setOnCheckedChangeListener { _, isChecked ->
            onToggle(item, isChecked)
        }

        holder.btnDelete.setOnClickListener {
            onDelete(item)
        }
    }

    override fun getItemCount(): Int = items.size

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val ivThumb: ImageView = view.findViewById(R.id.ivThumb)
        val tvName: TextView = view.findViewById(R.id.tvName)
        val tvMeta: TextView = view.findViewById(R.id.tvMeta)
        val switchEnabled: MaterialSwitch = view.findViewById(R.id.switchEnabled)
        val btnDelete: ImageButton = view.findViewById(R.id.btnDelete)
    }
}
