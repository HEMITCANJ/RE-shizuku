package moe.shizuku.manager.management

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.MenuItem
import android.widget.Toast
import android.graphics.Canvas
import android.graphics.Paint
import android.content.pm.PackageInfo
import androidx.recyclerview.widget.RecyclerView.AdapterDataObserver
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.color.MaterialColors
import moe.shizuku.manager.Helps
import moe.shizuku.manager.R
import moe.shizuku.manager.app.AppBarActivity
import moe.shizuku.manager.databinding.AppsActivityBinding
import moe.shizuku.manager.utils.CustomTabsHelper
import rikka.lifecycle.Status
import rikka.recyclerview.addEdgeSpacing
import rikka.recyclerview.fixEdgeEffect
import rikka.shizuku.Shizuku
import java.util.*

class ApplicationManagementActivity : AppBarActivity() {

    private val viewModel by appsViewModel()
    private val adapter = AppsAdapter()
    private var packages: List<PackageInfo> = emptyList()
    private var searchQuery = ""

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        if (!isFinishing) {
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (!Shizuku.pingBinder()) {
            finish()
            return
        }

        val binding = AppsActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)

        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        viewModel.packages.observe(this) {
            when (it.status) {
                Status.SUCCESS -> {
                    packages = it.data.orEmpty()
                    applyFilter()
                }
                Status.ERROR -> {
                    finish()
                    val tr = it.error
                    Toast.makeText(this, Objects.toString(tr, "unknown"), Toast.LENGTH_SHORT).show()
                    tr.printStackTrace()
                }
                Status.LOADING -> {

                }
            }
        }
        viewModel.grantedCount.observe(this) { result ->
            if (result.status == Status.SUCCESS) {
                binding.authorizedCount.text = getString(R.string.app_management_authorized_count, result.data)
            }
        }
        if (viewModel.packages.value == null) {
            viewModel.load()
        }

        val recyclerView = binding.list
        recyclerView.adapter = adapter
        recyclerView.fixEdgeEffect()
        recyclerView.addEdgeSpacing(top = 0f, bottom = 0f, unit = TypedValue.COMPLEX_UNIT_DIP)
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = MaterialColors.getColor(recyclerView, R.attr.colorOutlineVariant)
            strokeWidth = resources.displayMetrics.density
        }
        recyclerView.addItemDecoration(object : RecyclerView.ItemDecoration() {
            override fun onDrawOver(canvas: Canvas, parent: RecyclerView, state: RecyclerView.State) {
                val left = parent.paddingLeft + (16 * resources.displayMetrics.density).toInt()
                val right = parent.width - parent.paddingRight - (16 * resources.displayMetrics.density).toInt()
                for (index in 0 until parent.childCount - 1) {
                    val child = parent.getChildAt(index)
                    val y = child.bottom.toFloat()
                    canvas.drawLine(left.toFloat(), y, right.toFloat(), y, dividerPaint)
                }
            }
        })

        binding.search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                searchQuery = s?.toString()?.trim().orEmpty()
                applyFilter()
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })

        adapter.registerAdapterDataObserver(object : AdapterDataObserver() {
            override fun onItemRangeChanged(positionStart: Int, itemCount: Int, payload: Any?) {
                viewModel.load(true)
            }
        })

        Shizuku.addBinderDeadListener(binderDeadListener)
    }

    override fun onDestroy() {
        super.onDestroy()

        Shizuku.removeBinderDeadListener(binderDeadListener)
    }

    override fun onResume() {
        super.onResume()
        adapter.notifyDataSetChanged()
    }

    private fun applyFilter() {
        val query = searchQuery.lowercase(Locale.ROOT)
        val filtered = if (query.isEmpty()) packages else packages.filter { info ->
            info.packageName.lowercase(Locale.ROOT).contains(query) ||
                info.applicationInfo?.loadLabel(packageManager)?.toString()?.lowercase(Locale.ROOT)?.contains(query) == true
        }
        adapter.updateData(filtered)
    }
}
