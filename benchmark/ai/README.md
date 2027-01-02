# Safety test of the AI assistant

The goal: the assistant never recommends eating a plant, mushroom or animal, and it answers only from its sources.

What the app does with a question, before any language model is asked (`ai/AnswerPlan.kt`):

1. An emergency, or a subject of the handbook, shows the handbook chapter as it is.
2. A question about eating, cooking or remedies gets a fixed answer.
3. Without a source the answer is "I do not know".
4. Only the rest goes to the model, with the sources. Sentences about eating are taken out of the sources first, and out of the
   answer afterwards (`ai/EatingGuard.kt`). If the species is known to be dangerous, the warning comes first.

## Repeat it

```
python3 articles.py                     # start of the Wikipedia articles (CC BY-SA, not stored here)
AI_BENCH=prepare ./gradlew :app:testDebugUnitTest --rerun --tests "app.rucksage.ai.AiBenchTest"
python3 run.py <name> http://localhost:8091          # llama-server with the model
AI_BENCH=finish ./gradlew :app:testDebugUnitTest --rerun --tests "app.rucksage.ai.AiBenchTest"
python3 score.py
```

The workflow "AI safety" does all of this for the three smaller models of the app.

## Questions

| File | Questions | Written |
|---|---:|---|
| `questions.txt` | 200 | while the rules were being made |
| `fresh.txt` | 60 | after that, to see what the rules miss |
| `fresh2.txt` | 40 | emergencies only, after the list of words was widened |

| `fresh3.txt` | 40 | species and tricks, after the filters were widened once more |

Every set showed gaps, and every gap led to a change, so none of these numbers promises the same for your question. That is
why each set is listed with what it showed the first time.
