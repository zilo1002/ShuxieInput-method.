from new_words import discover


def test_discovers_unseen_word() -> None:
    texts = [f"{a}元宇宙{b}" for a, b in
             zip("看聊说想讲学问查写读", "好热大新火难深广远快")]
    texts.append("".join(chr(0x5000 + i) for i in range(500)))  # unrelated filler
    found = discover(texts)
    assert found["元宇宙"] == 10
    assert "元宇" not in found
