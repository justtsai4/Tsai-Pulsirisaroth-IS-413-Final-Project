
package com.example.fingerpainthwf26;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.nex3z.fingerpaintview.FingerPaintView;

import org.tensorflow.lite.Interpreter;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Random;

public class MainActivity extends AppCompatActivity {

    private FingerPaintView fingerPaintView;
    private RadioGroup colorRadioGroup;

    private TextView problemText;
    private TextView scoreText;
    private TextView resultText;

    private Button submitButton;
    private Button clearButton;
    private Button nextButton;
    private Button submitColorButton;

    private Interpreter interpreter;
    private Random random;

    private int num1;
    private int num2;
    private int correctAnswer;
    private int score = 0;

    private boolean answeredCurrentQuestion = false;

    private static final String STATE_NUM1 = "num1";
    private static final String STATE_NUM2 = "num2";
    private static final String STATE_ANSWER = "correctAnswer";
    private static final String STATE_SCORE = "score";
    private static final String STATE_ANSWERED = "answered";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        random = new Random();

        // Connects the Java variables to the XML views.
        fingerPaintView = findViewById(R.id.finger_paint_view);
        colorRadioGroup = findViewById(R.id.colorRadioGroup);

        problemText = findViewById(R.id.problemText);
        scoreText = findViewById(R.id.scoreText);
        resultText = findViewById(R.id.resultText);

        submitButton = findViewById(R.id.submitButton);
        clearButton = findViewById(R.id.btn_clear);
        nextButton = findViewById(R.id.nextButton);
        submitColorButton = findViewById(R.id.submitColorButton);

        // Sets the default pen color.
        colorRadioGroup.check(R.id.redRadio);
        applyPenColor();

        scoreText.setText("Score: " + score);

        // Loads the MNIST model.
        loadModel();

        if (savedInstanceState != null) {
            restoreGameState(savedInstanceState);
        } else {
            generateProblem();
        }

        // Sets up the button listeners.
        submitButton.setOnClickListener(new CheckAnswerListener());
        clearButton.setOnClickListener(new ClearDrawingListener());
        nextButton.setOnClickListener(new NextQuestionListener());
        submitColorButton.setOnClickListener(new ApplyColorListener());
    }

    // Loads the TensorFlow Lite model from the assets folder.
    private void loadModel() {
        try {
            ByteBuffer modelBuffer = loadModelFile();
            interpreter = new Interpreter(modelBuffer);

        } catch (IOException | IllegalArgumentException e) {
            Toast.makeText(
                    this,
                    "Unable to load the MNIST model.",
                    Toast.LENGTH_LONG
            ).show();
        }
    }

    // Reads the digit.tflite model file.
    private ByteBuffer loadModelFile() throws IOException {

        try (InputStream inputStream = getAssets().open("digit.tflite")) {

            byte[] modelBytes = new byte[inputStream.available()];
            int bytesRead = inputStream.read(modelBytes);

            if (bytesRead != modelBytes.length) {
                throw new IOException("Could not read the entire model file.");
            }

            ByteBuffer buffer = ByteBuffer.allocateDirect(modelBytes.length);
            buffer.order(ByteOrder.nativeOrder());
            buffer.put(modelBytes);
            buffer.rewind();

            return buffer;
        }
    }

    // Generates an addition problem with an answer between 0 and 9.
    private void generateProblem() {

        num1 = random.nextInt(10);
        num2 = random.nextInt(10 - num1);

        correctAnswer = num1 + num2;
        answeredCurrentQuestion = false;

        problemText.setText(num1 + " + " + num2 + " = ?");
        resultText.setText("Draw your answer below.");

        submitButton.setEnabled(true);
        nextButton.setEnabled(false);
    }

    // Changes the pen color
    private void applyPenColor() {

        int selectedColor = colorRadioGroup.getCheckedRadioButtonId();

        if (selectedColor == R.id.redRadio) {
            fingerPaintView.getPen().setColor(Color.RED);
            fingerPaintView.getPen().setStrokeWidth(48);

        } else if (selectedColor == R.id.greenRadio) {
            fingerPaintView.getPen().setColor(Color.GREEN);
            fingerPaintView.getPen().setStrokeWidth(48);

        } else if (selectedColor == R.id.blueRadio) {
            fingerPaintView.getPen().setColor(Color.BLUE);
            fingerPaintView.getPen().setStrokeWidth(48);
        }
    }

    // Checks the user's drawing using the MNIST model.
    private void checkAnswer() {

        if (interpreter == null) {
            Toast.makeText(
                    this,
                    "The model is not loaded.",
                    Toast.LENGTH_SHORT
            ).show();
            return;
        }

        if (answeredCurrentQuestion) {
            return;
        }

        // Gets the drawing from the screen.
        Bitmap drawing = fingerPaintView.exportToBitmap(
                fingerPaintView.getWidth(),
                fingerPaintView.getHeight()
        );

        // Converts the drawing into the format used by MNIST.
        float[][][] input = prepareMnistInput(drawing);

        // Runs the model. Then finds the prediction with the highest probability.
        float[][] output = new float[1][10];
        interpreter.run(input, output);

        // Finds the prediction with the highest probability.
        int predictedNumber = 0;

        for (int i = 0; i < 10; i++) {
            android.util.Log.d(
                    "MNIST",
                    "Digit " + i + ": " + output[0][i]
            );

            if (output[0][i] > output[0][predictedNumber]) {
                predictedNumber = i;
            }
        }

        answeredCurrentQuestion = true;

        // Compares the prediction with the correct answer.
        if (predictedNumber == correctAnswer) {
            score++;

            resultText.setText(
                    "Correct! The model predicted " + predictedNumber + "."
            );

        } else {
            resultText.setText(
                    "Not quite! The model predicted " + predictedNumber
                            + ". The answer was " + correctAnswer + "."
            );
        }

        scoreText.setText("Score: " + score);

        submitButton.setEnabled(false);
        nextButton.setEnabled(true);
    }

    // Converts the drawing into a 28 by 28 MNIST image.
    private float[][][] prepareMnistInput(Bitmap originalBitmap) {

        int width = originalBitmap.getWidth();
        int height = originalBitmap.getHeight();

        int backgroundColor = originalBitmap.getPixel(0, 0);

        int backgroundRed = Color.red(backgroundColor);
        int backgroundGreen = Color.green(backgroundColor);
        int backgroundBlue = Color.blue(backgroundColor);

        // Makes an image where the handwritten digit is white.
        Bitmap inkBitmap = Bitmap.createBitmap(
                width, height, Bitmap.Config.ARGB_8888
        );

        int minX = width;
        int minY = height;
        int maxX = -1;
        int maxY = -1;

        // Finds the drawing and makes the colored strokes to be white.
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {

                int pixel = originalBitmap.getPixel(x, y);

                int red = Color.red(pixel);
                int green = Color.green(pixel);
                int blue = Color.blue(pixel);

                int redDifference = Math.abs(red - backgroundRed);
                int greenDifference = Math.abs(green - backgroundGreen);
                int blueDifference = Math.abs(blue - backgroundBlue);

                int inkStrength = Math.max(
                        redDifference,
                        Math.max(greenDifference, blueDifference)
                );

                if (inkStrength > 25) {

                    if (x < minX) minX = x;
                    if (x > maxX) maxX = x;
                    if (y < minY) minY = y;
                    if (y > maxY) maxY = y;

                    int intensity = Math.min(255, inkStrength);

                    inkBitmap.setPixel(
                            x,
                            y,
                            Color.rgb(intensity, intensity, intensity)
                    );

                } else {
                    inkBitmap.setPixel(x, y, Color.BLACK);
                }
            }
        }

        // Creates the final 28 by 28 pixel image.
        Bitmap mnistBitmap = Bitmap.createBitmap(
                28, 28, Bitmap.Config.ARGB_8888
        );

        Canvas canvas = new Canvas(mnistBitmap);
        canvas.drawColor(Color.BLACK);

        // Resize the drawing if there was something written.
        if (maxX >= minX && maxY >= minY) {

            int cropWidth = maxX - minX + 1;
            int cropHeight = maxY - minY + 1;

            Bitmap croppedBitmap = Bitmap.createBitmap(
                    inkBitmap,
                    minX,
                    minY,
                    cropWidth,
                    cropHeight
            );

            // Keeps the digit proportional to the screen and makes it 20 pixels.
            float scale = 20f / Math.max(cropWidth, cropHeight);

            int newWidth = Math.max(1, Math.round(cropWidth * scale));
            int newHeight = Math.max(1, Math.round(cropHeight * scale));

            Bitmap resizedBitmap = Bitmap.createScaledBitmap(
                    croppedBitmap,
                    newWidth,
                    newHeight,
                    true
            );

            // Centers the handwritten digit into a 28 by 28 image
            float left = (28 - newWidth) / 2f;
            float top = (28 - newHeight) / 2f;

            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

            canvas.drawBitmap(
                    resizedBitmap,
                    left,
                    top,
                    paint
            );
        }

        // Converts pixels into values between 0 and 1
        float[][][] input = new float[1][28][28];

        for (int y = 0; y < 28; y++) {
            for (int x = 0; x < 28; x++) {

                int pixel = mnistBitmap.getPixel(x, y);
                float brightness = Color.red(pixel);

                input[0][y][x] = brightness / 255f;
            }
        }

        return input;
    }

    // Saves the game information when the activity restarts
    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);

        outState.putInt(STATE_NUM1, num1);
        outState.putInt(STATE_NUM2, num2);
        outState.putInt(STATE_ANSWER, correctAnswer);
        outState.putInt(STATE_SCORE, score);
        outState.putBoolean(STATE_ANSWERED, answeredCurrentQuestion);
    }

    // Restores the game information when the activity restarts
    private void restoreGameState(Bundle state) {

        num1 = state.getInt(STATE_NUM1);
        num2 = state.getInt(STATE_NUM2);
        correctAnswer = state.getInt(STATE_ANSWER);
        score = state.getInt(STATE_SCORE);
        answeredCurrentQuestion = state.getBoolean(STATE_ANSWERED);

        problemText.setText(num1 + " + " + num2 + " = ?");
        scoreText.setText("Score: " + score);

        submitButton.setEnabled(!answeredCurrentQuestion);
        nextButton.setEnabled(answeredCurrentQuestion);

        if (answeredCurrentQuestion) {
            resultText.setText("Answer submitted. Select Next Question.");
        } else {
            resultText.setText("Draw your answer below.");
        }
    }

    // Listener for checking the answer the user inputs.
    private class CheckAnswerListener implements View.OnClickListener {

        @Override
        public void onClick(View view) {
            checkAnswer();
        }
    }

    // Listener for clearing the drawing.
    private class ClearDrawingListener implements View.OnClickListener {

        @Override
        public void onClick(View view) {
            fingerPaintView.clear();
            resultText.setText("Drawing cleared. Try again.");
        }
    }

    // Listener for generating the next math problem
    private class NextQuestionListener implements View.OnClickListener {

        @Override
        public void onClick(View view) {
            fingerPaintView.clear();
            generateProblem();
        }
    }

    // Listener for applying the pen color the user selects
    private class ApplyColorListener implements View.OnClickListener {

        @Override
        public void onClick(View view) {
            applyPenColor();

            Toast.makeText(
                    MainActivity.this,
                    "Pen color updated.",
                    Toast.LENGTH_SHORT
            ).show();
        }
    }

    // Also closes the TensorFlow Lite model when the activity closes.
    @Override
    protected void onDestroy() {
        super.onDestroy();

        if (interpreter != null) {
            interpreter.close();
            interpreter = null;
        }
    }
}
