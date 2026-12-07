package com.example.speakerlowcut

import android.content.IntentFilter
import android.media.audiofx.AudioEffect
import android.os.Build
import android.os.Bundle
import android.widget.SeekBar
import androidx.appcompat.app.AppCompatActivity
import com.example.speakerlowcut.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val sessionReceiver = AudioSessionReceiver()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val enabled = SpeakerEqManager.isEnabled(this)
        val cutPercent = SpeakerEqManager.getCutPercent(this)

        binding.switchLowCut.isChecked = enabled
        binding.seekLowCut.progress = cutPercent
        updateCutLabel(cutPercent)

        SpeakerEqManager.attachSession(this, 0)
        SpeakerEqManager.applySettings(this)
        refreshStatus()

        binding.switchLowCut.setOnCheckedChangeListener { _, isChecked ->
            SpeakerEqManager.setEnabled(this, isChecked)
            SpeakerEqManager.applySettings(this)
            refreshStatus()
        }

        binding.seekLowCut.max = 100
        binding.seekLowCut.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                updateCutLabel(progress)
                SpeakerEqManager.setCutPercent(this@MainActivity, progress)
                SpeakerEqManager.applySettings(this@MainActivity)
                refreshStatus()
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })

        binding.btnRefresh.setOnClickListener {
            SpeakerEqManager.attachSession(this, 0)
            SpeakerEqManager.applySettings(this)
            refreshStatus()
        }
    }

    override fun onResume() {
        super.onResume()
        val filter = IntentFilter().apply {
            addAction(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION)
            addAction(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(sessionReceiver, filter, RECEIVER_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(sessionReceiver, filter)
        }
        SpeakerEqManager.applySettings(this)
        refreshStatus()
    }

    override fun onPause() {
        super.onPause()
        try {
            unregisterReceiver(sessionReceiver)
        } catch (_: IllegalArgumentException) {
        }
    }

    private fun updateCutLabel(percent: Int) {
        binding.tvCutValue.text = "Low-Frequency Cut: $percent%"
    }

    private fun refreshStatus() {
        val activeText = if (SpeakerEqManager.isEnabled(this)) {
            "Active (listening for sessions + session 0)"
        } else {
            "Off (flat / bypassed)"
        }
        binding.tvStatus.text = activeText
        binding.tvBands.text = SpeakerEqManager.getBandSummary(this)
    }
}
