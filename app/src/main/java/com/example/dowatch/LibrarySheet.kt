package com.example.dowatch

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.os.bundleOf
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.dowatch.data.Show
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import kotlinx.coroutines.launch
import java.time.LocalDate

class LibrarySheet : BottomSheetDialogFragment(R.layout.library_sheet) {
    companion object {
        fun create(status: String, heading: String) = LibrarySheet().apply {
            arguments = bundleOf("status" to status, "heading" to heading)
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val grid = view.findViewById<RecyclerView>(R.id.resultarea)
        grid.layoutManager = GridLayoutManager(requireContext(), 3)
        grid.adapter = Posters { anchor, id ->
            (requireParentFragment() as HomeFragment).showMoviePopup(anchor, id)
        }
    }

    override fun onStart() {
        super.onStart()
        val sheet = dialog as BottomSheetDialog
        val height = requireActivity().windowManager.currentWindowMetrics.bounds.height()
        requireView().layoutParams.height = (height * 0.85f).toInt()
        requireView().requestLayout()
        sheet.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        sheet.behavior.skipCollapsed = true
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    internal fun refresh() {
        val root = view ?: return
        val grid = root.findViewById<RecyclerView>(R.id.resultarea)
        val heading = root.findViewById<TextView>(R.id.categoryHeading)
        val status = requireArguments().getString("status")
        val label = requireArguments().getString("heading")
        val dao = (requireActivity().application as Application).database.showDao()
        viewLifecycleOwner.lifecycleScope.launch {
            val today = LocalDate.now()
            val entries = dao.getAllShows().filter { it.status == status && !it.isNewRelease(today) }
            if (entries.isEmpty()) {
                dismissAllowingStateLoss()
                return@launch
            }
            heading.text = getString(R.string.category_count, label, entries.size)
            (grid.adapter as Posters).submit(entries.inLibraryOrder(status.orEmpty()))
        }
    }

    // Measure the original XML at its natural size, then give RecyclerView
    // the scaled height so the next row starts just below the card.
    private class Cell(parent: ViewGroup) : FrameLayout(parent.context) {
        val card = LayoutInflater.from(context).inflate(R.layout.moviecardforbtnsheet, this, false)

        init {
            layoutParams = RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
            card.pivotX = 0f
            card.pivotY = 0f
            addView(card)
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val natural = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
            card.measure(natural, natural)
            val width = MeasureSpec.getSize(widthMeasureSpec)
            val scale = minOf(1f, width.toFloat() / card.measuredWidth.coerceAtLeast(1))
            card.scaleX = scale
            card.scaleY = scale
            card.translationX = (width - card.measuredWidth * scale) / 2f
            val gap = (8 * resources.displayMetrics.density).toInt()
            val height = kotlin.math.ceil(card.measuredHeight * scale).toInt() + gap
            setMeasuredDimension(width, resolveSize(height, heightMeasureSpec))
        }
    }

    private class Holder(val cell: Cell) : RecyclerView.ViewHolder(cell)

    private class Posters(val onLongPress: (View, Int) -> Unit) : RecyclerView.Adapter<Holder>() {
        private var shows = emptyList<Show>()

        fun submit(entries: List<Show>) {
            if (shows == entries) return
            shows = entries
            notifyDataSetChanged()
        }

        override fun getItemCount() = shows.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = Holder(Cell(parent))

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val show = shows[position]
            holder.cell.card.bindMovieCard(show)
            holder.itemView.setOnLongClickListener {
                onLongPress(it, show.id)
                true
            }
            holder.itemView.setOnClickListener {
                holder.cell.card.findViewById<android.widget.ImageView>(R.id.img)
                    .openPoster(Intent(it.context, usr_details::class.java)
                    .putExtra("SHOW_ID", show.id))
            }
        }
    }
}
