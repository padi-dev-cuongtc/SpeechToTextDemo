package com.example.speechtotextdemo

import android.content.Intent
import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.speechtotextdemo.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        setupAction()

    }

    private fun setupAction() {
        binding.btnViettel.setOnClickListener {
            gotoTranscriptActivity(TranscriptWrapper.VIETTEL)
        }

        binding.btnFPT.setOnClickListener {
            gotoTranscriptActivity(TranscriptWrapper.FPT)
        }
    }

    private fun gotoTranscriptActivity(option: Int) {
        val intent = Intent(this, TranscriptActivity::class.java)
        intent.putExtra(TranscriptWrapper.NAME, option)
        startActivity(intent)
    }


}