import unittest

from compare import score, stream, validate


class CompareTest(unittest.TestCase):
    def test_partial_words_are_never_counted_as_final(self):
        self.assertEqual(score("A razy dwa?", "Dwa razy dwa."), (1, 3))
        self.assertEqual(score("A Wi-Fi?", "a wifi"), (0, 2))
        self.assertEqual(score("nie ten drugi", ""), (3, 3))
        self.assertEqual(score("pytanie", "pytanie obce"), (1, 1))

    def test_rejects_replaced_or_excessive_audio_before_upload(self):
        for parts in ([b"replacement"], [bytes(121 * 32000)]):
            with self.assertRaises(ValueError):
                validate(parts)

    def test_pcm_stream_preserves_every_sample(self):
        pcm = bytes(range(256)) * 14
        self.assertEqual([len(chunk) for chunk in stream(pcm)], [1280, 1280, 1024])
        self.assertEqual(b"".join(stream(pcm)), pcm)
