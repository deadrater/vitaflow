# VITAFLOW LAB 0.0.3-alpha: локальный AI

Модель: [Gemma 4 E2B IT](https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm), LiteRT-LM 0.16.1 (синхронный API на Dispatchers.IO). Файл закреплён на ревизии b3ca0d2f076785a8f4b2219ddbd2bdb99954eae1, SHA-256 181938105e0eefd105961417e8da75903eacda102c4fce9ce90f50b97139a63c, размер 2588147712 байт. Источник метаданных: https://huggingface.co/tibaf/gemma. Проверка полного файла при загрузке/импорте, сохранение в noBackupFilesDir только после проверки. При несовпадении файл не используется. Модель отдельно от APK. Обязательно проверить доступность скачивания на физическом устройстве. Лицензия и условия модели: upstream model card.

Модель не получает сеть, фото уменьшаются до 1024 px по длинной стороне, выбираются через системный Photo Picker. 1–5 фотографий одной порции либо текст. CPU по умолчанию, GPU для экспериментов, vision CPU. Нативный движок освобождается после каждого запроса. Синхронный вызов не блокирует UI, но отмена нативной генерации пока не реализована. Загрузка отменяемая, без возобновления; не закрывать экран. Требуется ARM64. NPU, камера, превью фото, нутриенты, дневник не реализованы.

Результат: JSON с именем блюда, компонентами, приблизительной массой (null для неизвестной), способом обработки и неопределённостями. Валидатор не принимает отрицательные/неправдоподобные значения. Некорректный JSON показывается как исходный ответ, без автоматического сохранения.

Тест на телефоне: загрузить модель, проверить текст без сети, затем 1 и 5 фотографий одной порции. Сравнить CPU/GPU, записать время загрузки+генерации и ошибки. Замерять реальные массы на весах; точность не гарантируется. Если GPU не запускается, переключить CPU. Huawei Health Kit отложен до подтверждения регистрации разработчика.


## 0.0.3.2-alpha

Первый полевой тест: GPU, 48,4 с на фото супа; общий класс блюда распознан, но предложена неподтверждённая сливочная добавка, масса не определена, текст на английском при русском интерфейсе. Изменены промпты, язык по ресурсу UI с явным переключателем RU/EN, структурированный диапазон массы порции и компонентов, альтернативы, наблюдаемые признаки и уточняющий вопрос. Модель и её файл не меняются. Результат всё ещё требует подтверждения пользователем; диапазон может быть неизвестен. Улучшение точности и скорости на устройстве ещё не подтверждено.


## 0.0.4.1-alpha

Device feedback: 21.5 s CPU; response had a stray closing square bracket after the final question and did not incorporate a user clarification ("мясо картошка"). Use LiteRT-LM ResponseFormat JSON Schema where supported; fall back once to unconstrained generation if runtime throws. Strict parser repairs only the known trailing bracket after a question string, then validates the complete object as before. User answers are now separate factual input, visible in the UI and retained for the same selected meal; not appended as unlabeled text to the description. Invalid AI output no longer prevents manual nutrition entry. Device compatibility with constrained decoding and recognition accuracy still need testing.
