package com.retroplayarch.browser.retroplay

import android.content.Intent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.retroplayarch.R
import androidx.lifecycle.findViewTreeLifecycleOwner
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class PhoenixGameAdapter(
    private var games: List<GameItem>,
    private val onItemClick: (GameItem) -> Unit,
    private val onPlayClick: (GameItem) -> Unit
) : RecyclerView.Adapter<PhoenixGameAdapter.GameViewHolder>() {

    inner class GameViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val title: TextView = itemView.findViewById(R.id.title)
        val description: TextView = itemView.findViewById(R.id.description)
        val image: ImageView = itemView.findViewById(R.id.image)
        val playButton: View = itemView.findViewById(R.id.play_button)
        val favoriteButton: com.google.android.material.button.MaterialButton = itemView.findViewById(R.id.favorite_button)
        val favoriteIndicator: ImageView = itemView.findViewById(R.id.favorite_indicator)
        val saveIndicator: ImageView = itemView.findViewById(R.id.save_indicator)

        fun bind(game: GameItem) {
            title.text = game.title
            description.text = game.description ?: "No description"
            
            if (game.thumbnailCandidates.isNotEmpty()) {
                val requests = game.thumbnailCandidates
                    .map { java.io.File(it) }
                    .filter { 
                        val exists = it.exists() && it.length() > 0
                        if (!exists) {
                             android.util.Log.d("ImageDebug", "MISSING: ${it.absolutePath}")
                        } else {
                             android.util.Log.d("ImageDebug", "FOUND: ${it.absolutePath}")
                        }
                        exists
                    } // Filter valid files
                    .map { file ->
                        com.bumptech.glide.Glide.with(itemView.context)
                            .load(file)
                            .signature(com.bumptech.glide.signature.ObjectKey(file.lastModified()))
                    }
                
                if (requests.isNotEmpty()) {
                    // Build Chain: Request 0 -> error(Request 1)...
                    var finalRequest = requests[0]
                    for (i in 1 until requests.size) {
                        finalRequest = finalRequest.error(requests[i])
                    }

                    finalRequest
                        .transition(com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions.withCrossFade())
                        .placeholder(R.drawable.ic_games_24)
                        .error(R.drawable.ic_games_24)
                        .into(image)
                } else {
                    // All candidates invalid
                    image.setImageResource(R.drawable.ic_games_24)
                }
            } else if (game.imagePath.isNotEmpty()) {
                 // Fallback for objects created without candidates (should happen less)
                 val file = java.io.File(game.imagePath)
                 com.bumptech.glide.Glide.with(itemView.context)
                    .load(file)
                    .signature(com.bumptech.glide.signature.ObjectKey(file.lastModified()))
                    .transition(com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions.withCrossFade())
                    .placeholder(R.drawable.ic_games_24)
                    .error(R.drawable.ic_games_24)
                    .into(image)
            } else {
                image.setImageResource(R.drawable.ic_games_24)
            }

            
            // Favorites (Async UI Update)
            itemView.findViewTreeLifecycleOwner()?.lifecycleScope?.launch {
                val isFav = PlaylistManager.isFavorite(itemView.context, game.path)
                favoriteIndicator.visibility = if (isFav) View.VISIBLE else View.GONE
                
                if (isFav) {
                    favoriteButton.setIconResource(R.drawable.ic_favorite_24)
                    favoriteButton.setIconTintResource(R.color.kitt_red)
                } else {
                    favoriteButton.setIconResource(R.drawable.ic_favorite_border_24)
                    favoriteButton.setIconTintResource(R.color.kitt_text_primary)
                }
            }
            
            // Save Indicator
            // Note: running file I/O on UI thread in bind can be laggy with large lists.
            // SaveManager uses a cache to mitigate this.
            // If core is DETECT, SaveManager fallback might fail if user uses folders.
            // But we can't easily resolve preferences here without async. 
            // For now, pass what we have. SaveManager handles "DETECT" by checking root.
            val containerCore = if (game.corePath.contains("DETECT")) null else game.corePath
            val hasSaves = com.retroplayarch.browser.retroplay.save.SaveManager.hasSaves(itemView.context, game.path, containerCore)
            if (hasSaves) {
                saveIndicator.visibility = View.VISIBLE
            } else {
                saveIndicator.visibility = View.GONE
            }

            favoriteButton.setOnClickListener {
                itemView.findViewTreeLifecycleOwner()?.lifecycleScope?.launch {
                     val newStatus = PlaylistManager.toggleFavorite(
                         itemView.context, 
                         game.path, 
                         game.title, 
                         "", 
                         "", 
                         "DETECT", 
                         "RetroPlay Favorites.lpl"
                     )
                     
                     favoriteIndicator.visibility = if (newStatus) View.VISIBLE else View.GONE
                     if (newStatus) {
                        favoriteButton.setIconResource(R.drawable.ic_favorite_24)
                        favoriteButton.setIconTintResource(R.color.kitt_red)
                     } else {
                        favoriteButton.setIconResource(R.drawable.ic_favorite_border_24)
                        favoriteButton.setIconTintResource(R.color.kitt_text_primary)
                     }
                }
            }

            itemView.setOnClickListener { onItemClick(game) }
            playButton.setOnClickListener { onPlayClick(game) }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): GameViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_game_modern, parent, false)
        return GameViewHolder(view)
    }

    override fun onBindViewHolder(holder: GameViewHolder, position: Int) {
        holder.bind(games[position])
    }

    override fun getItemCount(): Int = games.size

    fun updateData(newGames: List<GameItem>) {
        games = newGames
        notifyDataSetChanged()
    }
}
