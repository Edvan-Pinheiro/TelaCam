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
import com.telaview.capture.model.CaptureDeviceInfo

class DeviceAdapter(
    private var items: List<CaptureDeviceInfo>,
    private val onDeviceSelected: (CaptureDeviceInfo) -> Unit
) : RecyclerView.Adapter<DeviceAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvName: TextView = view.findViewById(R.id.tvDeviceName)
        val tvId: TextView = view.findViewById(R.id.tvDeviceId)
        val ivCheck: ImageView = view.findViewById(R.id.ivDeviceCheck)
        val rootLayout: View = view
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_device, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        val context = holder.itemView.context
        holder.tvName.text = item.displayName
        holder.tvId.text = item.idString
        holder.ivCheck.visibility = if (item.isSelected) View.VISIBLE else View.INVISIBLE

        if (item.isSelected) {
            holder.rootLayout.setBackgroundResource(R.drawable.bg_pill_button_active)
            holder.tvName.setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            holder.tvId.setTextColor(ContextCompat.getColor(context, R.color.brand_emerald_mint))
        } else {
            holder.rootLayout.setBackgroundResource(R.drawable.bg_pill_button)
            holder.tvName.setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            holder.tvId.setTextColor(ContextCompat.getColor(context, R.color.text_dim))
        }

        holder.rootLayout.setOnClickListener {
            onDeviceSelected(item)
        }
    }

    override fun getItemCount(): Int = items.size

    fun updateItems(newItems: List<CaptureDeviceInfo>) {
        val diff = DiffUtil.calculateDiff(object : DiffUtil.Callback() {
            override fun getOldListSize(): Int = items.size
            override fun getNewListSize(): Int = newItems.size
            override fun areItemsTheSame(oldPos: Int, newPos: Int): Boolean =
                items[oldPos].device.deviceId == newItems[newPos].device.deviceId
            override fun areContentsTheSame(oldPos: Int, newPos: Int): Boolean =
                items[oldPos] == newItems[newPos]
        })
        items = newItems
        diff.dispatchUpdatesTo(this)
    }
}
