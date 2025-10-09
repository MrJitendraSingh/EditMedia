package com.mj.editmedia.core.theme

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp

@Composable
fun CapTextButton(text: String,
                  modifier: Modifier = Modifier,
                  onClick: () -> Unit){
    TextButton(onClick = {onClick()}) {
        Text(text = text,
            modifier = modifier,
            style = TextStyle(
                color = White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            ),
            textAlign = TextAlign.Center
        )
    }
}