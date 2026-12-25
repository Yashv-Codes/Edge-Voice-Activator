import javax.sound.sampled.*;

public class TestMic {
    public static void main(String[] args) {
        System.out.println("Checking available audio recording devices...");
        AudioFormat format = new AudioFormat(16000.0f, 16, 1, true, false);
        DataLine.Info info = new DataLine.Info(TargetDataLine.class, format);

        if (!AudioSystem.isLineSupported(info)) {
            System.err.println("X Line not supported for format 16kHz 16-bit mono.");
            return;
        }

        try (TargetDataLine line = (TargetDataLine) AudioSystem.getLine(info)) {
            line.open(format);
            line.start();
            System.out.println(">>> SUCCESS! Microphone opened successfully.");
            System.out.println("Listening for 5 seconds... Say something!");

            byte[] buffer = new byte[2048];
            long end = System.currentTimeMillis() + 5000;
            while (System.currentTimeMillis() < end) {
                int read = line.read(buffer, 0, buffer.length);
                double sum = 0;
                for (int i = 0; i < read - 1; i += 2) {
                    short sample = (short) ((buffer[i + 1] << 8) | (buffer[i] & 0xff));
                    sum += sample * sample;
                }
                double rms = Math.sqrt(sum / (read / 2));
                if (rms > 500) {
                    System.out.println("Audio detected! Level: " + (int)rms);
                }
            }
            System.out.println("Microphone hardware test completed successfully.");
        } catch (Exception e) {
            System.err.println("X Microphone acquisition failed: " + e.getMessage());
            e.printStackTrace();
        }
    }
}
