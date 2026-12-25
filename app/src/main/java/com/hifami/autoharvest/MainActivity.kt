package com.hifami.autoharvest

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.hifami.autoharvest.databinding.ActivityMainBinding
import kotlin.math.roundToInt
import kotlin.math.roundToLong

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var templateAdapter: TemplateAdapter
    private var pendingSourceBitmap: Bitmap? = null

    private val pickImageLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            openCropEditor(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupRecyclerView()
        setupListeners()
        loadConfigToUi()
        TemplateStore.ensureDefaultsLoaded(this)
        refreshTemplates()
    }

    override fun onResume() {
        super.onResume()
        updateServiceStatusUi()
    }

    private fun setupRecyclerView() {
        templateAdapter = TemplateAdapter(
            onToggle = { item, enabled ->
                TemplateStore.setEnabled(this, item.id, enabled)
            },
            onDelete = { item ->
                TemplateStore.delete(this, item.id)
                refreshTemplates()
            }
        )
        binding.rvTemplates.layoutManager = LinearLayoutManager(this)
        binding.rvTemplates.adapter = templateAdapter
    }

    private fun setupListeners() {
        binding.btnOpenAccessibility.setOnClickListener {
            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            startActivity(intent)
        }

        binding.btnToggleOverlay.setOnClickListener {
            val service = AutoHarvestService.instance
            if (service == null) {
                Toast.makeText(
                    this,
                    "Hãy bật Dịch vụ Trợ năng cho HiFami Auto Harvest trước!",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            if (service.isOverlayVisible()) {
                service.stopBot()
                service.hideOverlay()
            } else {
                service.showOverlay()
            }
            updateServiceStatusUi()
        }

        binding.btnAddTemplate.setOnClickListener {
            pickImageLauncher.launch("image/*")
        }

        binding.btnCancelCrop.setOnClickListener {
            closeCropEditor()
        }

        binding.btnSaveCrop.setOnClickListener {
            val cropped = binding.cropView.getCroppedBitmap()
            val dims = binding.cropView.getSourceDimensions()
            if (cropped == null || dims == null) {
                Toast.makeText(
                    this,
                    "Hãy chạm và kéo khung quanh icon cần thu hoạch trước khi lưu.",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            val name = binding.etTemplateName.text?.toString()?.trim().orEmpty()
            TemplateStore.add(this, name, cropped, dims.first, dims.second)
            cropped.recycle()
            closeCropEditor()
            refreshTemplates()
            Toast.makeText(this, "Đã lưu ảnh mẫu!", Toast.LENGTH_SHORT).show()
        }

        binding.sliderThreshold.addOnChangeListener { _, value, _ ->
            val pct = value.roundToInt()
            binding.tvThresholdLabel.text = "Độ giống tối thiểu: $pct%"
            BotConfig.setThreshold(this, pct / 100f)
        }

        binding.sliderInterval.addOnChangeListener { _, value, _ ->
            binding.tvIntervalLabel.text = String.format("Chu kỳ quét màn hình: %.1f giây", value)
            BotConfig.setScanIntervalMs(this, (value * 1000f).roundToLong())
        }

        binding.sliderCooldown.addOnChangeListener { _, value, _ ->
            binding.tvCooldownLabel.text = String.format("Nghỉ giữa 2 lần bấm cùng chỗ: %.1f giây", value)
            BotConfig.setTapCooldownMs(this, (value * 1000f).roundToLong())
        }
    }

    private fun loadConfigToUi() {
        val thresholdPct = (BotConfig.getThreshold(this) * 100f).roundToInt().toFloat()
        binding.sliderThreshold.value = thresholdPct.coerceIn(60f, 98f)
        binding.tvThresholdLabel.text = "Độ giống tối thiểu: ${thresholdPct.roundToInt()}%"

        val intervalSec = BotConfig.getScanIntervalMs(this) / 1000f
        binding.sliderInterval.value = intervalSec.coerceIn(0.5f, 10.0f)
        binding.tvIntervalLabel.text = String.format("Chu kỳ quét màn hình: %.1f giây", intervalSec)

        val cooldownSec = BotConfig.getTapCooldownMs(this) / 1000f
        binding.sliderCooldown.value = cooldownSec.coerceIn(0.5f, 10.0f)
        binding.tvCooldownLabel.text = String.format("Nghỉ giữa 2 lần bấm cùng chỗ: %.1f giây", cooldownSec)
    }

    private fun updateServiceStatusUi() {
        val service = AutoHarvestService.instance
        if (service != null) {
            binding.tvServiceStatus.text = "Đã bật Dịch vụ Trợ năng — Sẵn sàng chạy"
            binding.tvServiceStatus.setTextColor(ContextCompat.getColor(this, R.color.brand_green_dark))
            binding.tvServiceStatus.setBackgroundColor(ContextCompat.getColor(this, R.color.brand_green_light))
            binding.btnToggleOverlay.text = if (service.isOverlayVisible()) "Ẩn nút nổi" else "Hiện nút nổi"
        } else {
            binding.tvServiceStatus.text = "Chưa bật Dịch vụ Trợ năng (Accessibility)"
            binding.tvServiceStatus.setTextColor(ContextCompat.getColor(this, R.color.status_red))
            binding.tvServiceStatus.setBackgroundColor(ContextCompat.getColor(this, R.color.status_red_bg))
            binding.btnToggleOverlay.text = "Hiện nút nổi"
        }
    }

    private fun refreshTemplates() {
        val items = TemplateStore.list(this)
        templateAdapter.submitList(items)
        binding.tvEmptyTemplates.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun openCropEditor(uri: Uri) {
        try {
            val bitmap = contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            }
            if (bitmap == null) {
                Toast.makeText(this, "Không đọc được ảnh này.", Toast.LENGTH_SHORT).show()
                return
            }
            pendingSourceBitmap?.recycle()
            pendingSourceBitmap = bitmap
            binding.cropView.setBitmap(bitmap)
            binding.etTemplateName.setText("")
            binding.cardCropEditor.visibility = View.VISIBLE
        } catch (_: Exception) {
            Toast.makeText(this, "Lỗi khi mở ảnh.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun closeCropEditor() {
        binding.cardCropEditor.visibility = View.GONE
        pendingSourceBitmap?.recycle()
        pendingSourceBitmap = null
    }

    override fun onDestroy() {
        pendingSourceBitmap?.recycle()
        pendingSourceBitmap = null
        super.onDestroy()
    }
}
