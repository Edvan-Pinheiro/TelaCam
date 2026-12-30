package com.telaview.capture.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import com.telaview.capture.R
import com.telaview.capture.model.ResolutionItem

class ResolutionAdapter(
    private var items: List<ResolutionItem>,
    private val onResolutionSelected: (ResolutionItem) -> Unit
) : RecyclerView.Adapter<ResolutionAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvTitle: TextView = view.findViewById(R.id.tvResTitle)
        val tvSubtitle: TextView = view.findViewById(R.id.tvResSubtitle)
        val tvFhdBadge: TextView = view.findViewById(R.id.tvFhdBadge)
        val ivCheck: ImageView = view.findViewById(R.id.ivResCheck)
        val rootLayout: View = view
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_resolution, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        val context = holder.itemView.context
        holder.tvTitle.text = item.title
        holder.tvSubtitle.text = item.subtitle
        holder.tvFhdBadge.visibility = if (item.isFullHd) View.VISIBLE else View.GONE
        holder.ivCheck.visibility = if (item.isSelected) View.VISIBLE else View.INVISIBLE

        if (item.isSelected) {
            holder.rootLayout.setBackgroundResource(R.drawable.bg_pill_button_active)
            holder.tvTitle.setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            holder.tvSubtitle.setTextColor(ContextCompat.getColor(context, R.color.brand_emerald_mint))
        } else {
            holder.rootLayout.setBackgroundResource(R.drawable.bg_pill_button)
            holder.tvTitle.setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            holder.tvSubtitle.setTextColor(ContextCompat.getColor(context, R.color.text_dim))
        }

        holder.rootLayout.setOnClickListener {
            onResolutionSelected(item)
        }
    }

    override fun getItemCount(): Int = items.size

    fun updateItems(newItems: List<ResolutionItem>) {
        val diff = DiffUtil.calculateDiff(object : DiffUtil.Callback() {
            override fun getOldListSize(): Int = items.size
            override fun getNewListSize(): Int = newItems.size
            override fun areItemsTheSame(oldPos: Int, newPos: Int): Boolean =
                items[oldPos].width == newItems[newPos].width &&
                    items[oldPos].height == newItems[newPos].height
            override fun areContentsTheSame(oldPos: Int, newPos: Int): Boolean =
                items[oldPos] == newItems[newPos]
        })
        items = newItems
        diff.dispatchUpdatesTo(this)
    }
}
