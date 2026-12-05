package com.tvbox.xoilaclive.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.tvbox.xoilaclive.R
import com.tvbox.xoilaclive.databinding.ItemMatchCardBinding
import com.tvbox.xoilaclive.model.MatchItem

class MatchAdapter(
    private val onMatchClick: (MatchItem) -> Unit
) : ListAdapter<MatchItem, MatchAdapter.MatchViewHolder>(DiffCallback) {

    object DiffCallback : DiffUtil.ItemCallback<MatchItem>() {
        override fun areItemsTheSame(oldItem: MatchItem, newItem: MatchItem): Boolean =
            oldItem.id == newItem.id

        override fun areContentsTheSame(oldItem: MatchItem, newItem: MatchItem): Boolean =
            oldItem == newItem
    }

    inner class MatchViewHolder(
        private val binding: ItemMatchCardBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: MatchItem) {
            binding.tvLeague.text = item.league
            binding.tvStatusBadge.text = item.statusText
            binding.tvStatusBadge.setBackgroundResource(
                if (item.isLive) R.drawable.bg_badge_live else R.drawable.bg_badge_upcoming
            )
            binding.tvTimeDate.text = item.timeDate
            binding.tvHomeName.text = item.homeName
            binding.tvAwayName.text = item.awayName
            binding.tvScore.text = item.scoreText
            binding.tvCommentators.text = item.commentators

            Glide.with(binding.ivHomeLogo)
                .load(item.homeLogo.ifBlank { null })
                .placeholder(R.drawable.ic_club_placeholder)
                .error(R.drawable.ic_club_placeholder)
                .into(binding.ivHomeLogo)

            Glide.with(binding.ivAwayLogo)
                .load(item.awayLogo.ifBlank { null })
                .placeholder(R.drawable.ic_club_placeholder)
                .error(R.drawable.ic_club_placeholder)
                .into(binding.ivAwayLogo)

            binding.cardRoot.setOnFocusChangeListener { v, hasFocus ->
                val scale = if (hasFocus) 1.025f else 1.0f
                v.animate().scaleX(scale).scaleY(scale).setDuration(140).start()
            }

            binding.cardRoot.setOnClickListener {
                onMatchClick(item)
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MatchViewHolder {
        val binding = ItemMatchCardBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return MatchViewHolder(binding)
    }

    override fun onBindViewHolder(holder: MatchViewHolder, position: Int) {
        holder.bind(getItem(position))
    }
}
