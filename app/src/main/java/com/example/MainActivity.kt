package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.example.data.db.ChatDatabase
import com.example.data.repository.ChatRepository
import com.example.ui.ChatScreen
import com.example.ui.ChatViewModel
import com.example.ui.ChatViewModelFactory

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Initialize Room Database
        val database = ChatDatabase.getDatabase(this)
        
        val repository = ChatRepository(
            chatMessageDao = database.chatMessageDao(),
            knowledgeDao = database.knowledgeDao(),
            memoryDao = database.memoryDao(),
            appSettingDao = database.appSettingDao(),
            userDao = database.userDao(),
            chatThreadDao = database.chatThreadDao()
        )

        val viewModel: ChatViewModel by viewModels {
            ChatViewModelFactory(application, repository)
        }

        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    ChatScreen(viewModel = viewModel)
                }
            }
        }
    }
}
