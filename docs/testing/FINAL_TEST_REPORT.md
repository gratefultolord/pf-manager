# Итоговая проверка Personal Finance Manager — этап 13

**Статус проверки — COMPLETED.** Проверены реализация и требования, перечисленные в этапе 13. Оригинальное учебное задание в рабочем дереве, среди отслеживаемых файлов и в истории доступных Git-ссылок не найдено. Полное соответствие оригиналу и состав его обязательных и дополнительных требований остаются неподтверждёнными.

## Исходное состояние и сборки

Рабочее дерево `main` было чистым на `bc185e4`. Проверка выполнена на Java 21. Исходная сборка `mvn -B clean package` прошла с **1205** запусками в **51** тестовом наборе. Итоговый прогон включил **1209** запусков в тех же 51 наборах. Сопоставление отчётов Surefire подтвердило прежние количества во всех наборах, кроме четырёх, где добавлено по проверке.

| Команда | Тесты | Failures / Errors / Skipped | Результат |
|---|---:|---|---|
| `mvn -B clean package` до изменений | 1205 | 0 / 0 / 0 | BUILD SUCCESS |
| `mvn -B clean verify` | 1209 | 0 / 0 / 0 | BUILD SUCCESS |
| `mvn -B package` | 1209 | 0 / 0 / 0 | BUILD SUCCESS |
| `mvn -B dependency:tree` | — | — | BUILD SUCCESS |
| JUnit со случайным порядком классов и методов, seed 13 | 1209 | 0 / 0 / 0 | BUILD SUCCESS |

JaCoCo 0.8.16 подключён перед Surefire, HTML и XML формируются на фазе `verify` в `target/site/jacoco/`. Анализ выполнен на `target/site/jacoco/jacoco.xml`. Конфигурация охватывает весь production-код. Более поздние запуски `package` и случайного порядка не использованы при расчёте этих метрик. [Официальный выпуск JaCoCo](https://www.jacoco.org/jacoco/index.html)

## Фактическое покрытие

Соотношения в скобках показывают покрытые элементы и общий объём. Знак «—» означает отсутствие ветвей в счётчике класса.

| Область | Instructions | Lines | Branches | Methods | Classes |
|---|---:|---:|---:|---:|---:|
| Проект | 93.71% (9270/9892) | 92.93% (1998/2150) | 88.46% (621/702) | 97.22% (419/431) | 97.22% (70/72) |
| core | 99.55% (1108/1113) | 99.21% (252/254) | 97.06% (66/68) | 98.81% (83/84) | 100.00% (15/15) |
| application | 99.13% (2174/2193) | 99.55% (439/441) | 96.38% (133/138) | 97.54% (119/122) | 100.00% (30/30) |
| infrastructure | 94.48% (3680/3895) | 92.51% (753/814) | 90.04% (226/251) | 99.24% (131/132) | 100.00% (16/16) |
| cli | 94.71% (2308/2437) | 94.70% (554/585) | 87.50% (196/224) | 97.73% (86/88) | 100.00% (9/9) |
| Composition root | 0.00% (0/254) | 0.00% (0/56) | 0.00% (0/21) | 0.00% (0/5) | 0.00% (0/2) |

| Компонент | Instructions | Lines | Branches | Methods | Classes |
|---|---:|---:|---:|---:|---:|
| AuthService | 100.00% (98/98) | 100.00% (23/23) | 100.00% (8/8) | 100.00% (5/5) | 100.00% (1/1) |
| Pbkdf2PasswordHasher | 96.59% (198/205) | 95.92% (47/49) | 100.00% (10/10) | 100.00% (8/8) | 100.00% (1/1) |
| Wallet | 100.00% (562/562) | 100.00% (120/120) | 97.06% (33/34) | 100.00% (39/39) | 100.00% (1/1) |
| FinanceService | 100.00% (85/85) | 100.00% (17/17) | — | 100.00% (11/11) | 100.00% (1/1) |
| BudgetService | 96.22% (178/185) | 100.00% (39/39) | 100.00% (2/2) | 93.33% (14/15) | 100.00% (1/1) |
| StatisticsService | 97.82% (314/321) | 100.00% (53/53) | 100.00% (26/26) | 95.00% (19/20) | 100.00% (1/1) |
| NotificationService | 100.00% (47/47) | 100.00% (12/12) | — | 100.00% (4/4) | 100.00% (1/1) |
| TransferService | 98.74% (314/318) | 97.10% (67/69) | 85.29% (29/34) | 100.00% (8/8) | 100.00% (1/1) |
| DataExchangeService | 100.00% (147/147) | 100.00% (29/29) | 100.00% (2/2) | 100.00% (6/6) | 100.00% (1/1) |
| JsonSnapshotStorage | 92.78% (450/485) | 93.00% (93/100) | 100.00% (20/20) | 95.24% (20/21) | 100.00% (1/1) |
| JsonWalletStorage | 100.00% (471/471) | 100.00% (90/90) | 100.00% (12/12) | 100.00% (16/16) | 100.00% (1/1) |
| JsonUserStorage | 100.00% (248/248) | 100.00% (49/49) | 100.00% (12/12) | 100.00% (7/7) | 100.00% (1/1) |
| StorageJson | 98.02% (397/405) | 97.87% (92/94) | 95.45% (42/44) | 100.00% (16/16) | 100.00% (1/1) |
| AtomicFileWriter | 83.05% (98/118) | 82.76% (24/29) | 62.50% (5/8) | 100.00% (2/2) | 100.00% (1/1) |
| StorageLock | 70.41% (119/169) | 66.67% (32/48) | 66.67% (4/6) | 100.00% (7/7) | 100.00% (1/1) |
| FileDataExchange | 90.83% (327/360) | 89.90% (89/99) | 90.00% (27/30) | 100.00% (17/17) | 100.00% (1/1) |
| WalletCsv | 96.31% (810/841) | 93.83% (152/162) | 91.43% (64/70) | 100.00% (18/18) | 100.00% (1/1) |
| ConsoleApplication | 98.07% (457/466) | 97.25% (106/109) | 91.23% (52/57) | 100.00% (11/11) | 100.00% (1/1) |
| FinancialCommands | 93.97% (904/962) | 92.48% (209/226) | 82.89% (63/76) | 96.88% (31/32) | 100.00% (1/1) |
| DataExchangeCommands | 97.55% (239/245) | 96.49% (55/57) | 92.31% (12/13) | 100.00% (9/9) | 100.00% (1/1) |
| TransferCommands | 98.23% (111/113) | 96.97% (32/33) | 87.50% (7/8) | 100.00% (2/2) | 100.00% (1/1) |

### Интерпретация и пороги следующего этапа

Ориентиры этапа достигнуты. Покрытие строк — 92,93% при ориентире 90%, ветвей — 88,46% при ориентире 80%. Composition root входит в знаменатель. Он проверен запуском реального JAR в отдельных процессах без агента JaCoCo. Значение 0% не отражает результат этих запусков.

Наиболее значимые пробелы в инструментированном наборе — платформозависимые ошибки блокировки и атомарного перемещения, отдельные ветви очистки после ошибки ввода-вывода и поведение интерактивного системного терминала. Для `AtomicFileWriter` остаётся ветвь файловой системы без поддержки атомарного перемещения. Для `StorageLock` реальный конфликт между процессами проверен отдельно, однако он не увеличивает показатели JaCoCo. Часть непокрытых ветвей `TransferService` относится к коллизии случайных UUID и разбору нестандартных суффиксов.

Для этапа 14 рекомендую стартовые пороги на весь проект **90% строк и 85% ветвей**. Для core и application можно рассмотреть **95% строк и 90% ветвей** после настройки отчётов по пакетам. Проверку запуска JAR следует выполнять отдельным обязательным шагом. Жёсткие пороги в Maven в этом этапе не добавлены.

## Аудит тестов и обоснование изменений

Проведены инвентаризация всех 51 наборов и сверка запусков Surefire, поиск типовых слабых проверок по всему `src/test`, чтение проверок критических сценариев и независимый прогон в случайном порядке. В проверенных утверждениях ожидаемые денежные итоги заданы литералами или отдельными арифметическими инвариантами. Проверки согласованности сервисов дополнены сквозными проверками с фиксированными ожидаемыми суммами. Ошибки проверяются конкретными типами исключений. Поиск по набору не выявил `Thread.sleep()`, заведомо истинных `assertTrue(true)`, ожидания произвольного `RuntimeException` или подмены глобальных потоков JVM.

Тесты изоляции проверяют состояние обоих кошельков, включая категории, бюджеты и UUID. Файловые наборы используют временные каталоги. CLI-интеграции проверяют состояние домена и байты `CURRENT` вместе с сообщениями. Fault injection использует реальные операции записи с прерыванием на заявленной стадии. Случайный порядок прошёл без изменений тестовых ожиданий. Тест `TransactionTest` около строк 81–85 сравнивает время создания с двумя чтениями системных часов. При резком изменении системных часов такая проверка может быть нестабильной. В аудите не было её падений.

| Новая проверка | Какой риск закрывает |
|---|---|
| `integration/PersistenceIntegrationTest.java#shouldRejectUnsavableChangesBeforeMutationAndPersistNextValidAmount` | Сверхлимитный ввод дохода, расхода, бюджета, новой категории и переименования отклоняется до мутации. Проверяются байты указателя, число поколений, состояние кошелька и точная сумма `0.00000000000000000001` после нового сохранения и перезапуска |
| `infrastructure/storage/JsonSnapshotStorageTest.java#shouldRejectMalformedPasswordEncodingWhenLoadingOrRecovering` | Синтаксически корректный JSON со сломанным PBKDF2 отклоняется при загрузке и восстановлении. Диагностика исключает значение хеша, указатель сохраняется |
| `infrastructure/exchange/FileDataExchangeTest.java#shouldReplaceOnlyExternalHardLinkEntriesWithoutWritingToProtectedInodes` | Экспорт через внешние жёсткие ссылки заменяет только внешние записи каталога. Исходные inode и байты `CURRENT` и `.lock` сохранены. Для символических ссылок остаётся существующий тест запрета |
| `cli/FinancialCommandsTest.java#shouldDisambiguateUnknownCategoryNamesWithEmbeddedCommas` | В предупреждении различимы единое имя с запятой и несколько отдельных имён |

Для прежних тестов ожидания и сценарии сохранены. Тестовая сборка зависимостей `PersistenceIntegrationTest` использует production-проверку кошельков. Smoke-процессы не включены в JaCoCo.

## Дефекты

Пути production ниже относительны `src/main/java/io/github/gratefultolord/finance/`, а тестовые пути — `src/test/java/io/github/gratefultolord/finance/`. Строки в колонке «Место» относятся к исходному коммиту `bc185e4`.

| ID | Приоритет | Место | Воспроизведение и фактическое поведение | Ожидаемое поведение и последствия | Регрессия и статус |
|---|---|---|---|---|---|
| PF-13-01 | P2 | `cli/FinancialCommands.java:182`, `:302` и команды категорий на `:232`, `:251` | На исходном JAR доход с модулем scale 10 001, расход или лимит из 10 001 цифры и имя из 1 048 577 символов доходили до публикации. Каждый процесс завершался с кодом 1 после отказа сериализации. Старый `CURRENT` оставался идентичным | Ожидаемо несохраняемая команда отклоняется до мутации, пользователь продолжает работу. Предварительная сериализация копии использует реальные пределы storage и охватывает также суммарный размер документа | `PersistenceIntegrationTest.shouldRejectUnsavableChangesBeforeMutationAndPersistNextValidAmount`, исправлен |
| PF-13-02 | P2 | `Main.java:43`, `infrastructure/security/Pbkdf2PasswordHasher.java:43` | Подменить синтетический хеш в активном `users.json` на непустую строку неправильного формата. Исходный JAR запускал меню и при входе завершался с необработанным `IllegalArgumentException`. Значение хеша в стеке отсутствовало | Необходимо отклонить повреждённое поколение до запуска меню или публикации при восстановлении. Проверка формата использует существующий парсер PBKDF2 без вычисления ключа из пароля | `JsonSnapshotStorageTest.shouldRejectMalformedPasswordEncodingWhenLoadingOrRecovering`, исправлен. Поведение проверено дополнительно на JAR |
| PF-13-03 | P3 | `cli/FinancialCommands.java:371` | Указать отсутствующее имя `Дом, ремонт` в режиме «по одной строке». Соединение имён запятой даёт тот же текст, что отдельные `Дом` и `ремонт` | Имя с внутренней запятой должно быть визуально выделено | `FinancialCommandsTest.shouldDisambiguateUnknownCategoryNamesWithEmbeddedCommas`, исправлен |

Открытых дефектов P0–P2 в проверенной области не выявлено. Новая проверка PBKDF2 распознаёт структурно неверный формат хеша. Она не позволяет распознать подмену одного синтаксически корректного хеша другим. Гарантии против конкурентной подмены файлов процессом того же пользователя, отказа питания и сетевых файловых систем не проверялись. Полная предварительная сериализация кошелька увеличивает работу при изменяющих командах, пропорционально размеру кошелька. Лимиты и алгоритмы денежных вычислений не изменены.

## Матрица прослеживаемости

Идентификаторы `AUD-xx` относятся к проверке этапа 13. Нумерацию и формулировки оригинального учебного задания восстановить из репозитория не удалось.

| ID требования | Требование | Production-код | Проверяющие тесты или воспроизводимая проверка | Статус | Замечания |
|---|---|---|---|---|---|
| AUD-00 | Полный перечень требований оригинального задания | — | Поиск в рабочем дереве, `git ls-files` и `git log --all --name-only --format=` | UNVERIFIED | Реестр оригинала отсутствует, полнота обязательных и дополнительных требований неизвестна |
| AUD-01 | Регистрация, вход, нормализация и уникальность username | `application/service/AuthService.java`, `core/model/User.java`, `cli/ConsoleApplication.java` | `integration/AuthenticationIntegrationTest.java#shouldCompleteAuthenticationLifecycle`, `#shouldRejectDuplicateRegistrationIgnoringCase` | VERIFIED | Сессия остаётся локальной процессу |
| AUD-02 | Отдельные кошельки и запрет операций без сессии | `application/session/UserSession.java`, `core/model/User.java` | `integration/AuthenticationIntegrationTest.java#shouldIsolateWalletsWhenSwitchingUsers`, `integration/CategoryBudgetIntegrationTest.java#shouldRejectCategoryAndBudgetOperationsOutsideSession` | VERIFIED | Состояние двух пользователей проверяется отдельно |
| AUD-03 | Доходы, расходы, финансовые итоги и баланс | `application/service/FinanceService.java`, `core/model/TransactionTotals.java` | `integration/ConsoleApplicationIntegrationTest.java#shouldCompleteFinancialWorkflowAndPersistStateAcrossLogin`, JVM 1 и 4 | VERIFIED | Обычные расходы допускают отрицательный баланс |
| AUD-04 | Пользовательские категории и переименование | `application/service/CategoryService.java`, `core/model/Wallet.java` | `integration/CategoryBudgetIntegrationTest.java#shouldPreserveFinancialLinksAfterCategoryRename`, `integration/ConsoleApplicationIntegrationTest.java#shouldUseRenamedCategoryAcrossHistoryBudgetsStatisticsAndAlerts` | VERIFIED | Связи по UUID сохраняются |
| AUD-05 | Установка и изменение бюджетов | `application/service/BudgetService.java`, `core/model/Budget.java` | `integration/CategoryBudgetIntegrationTest.java#shouldUpdateBudgetWithoutChangingFinancialHistory`, JVM 1–4 | VERIFIED | Покрыты обычные и сверхлимитные расходы |
| AUD-06 | Статистика по категориям, фильтр периода, агрегация и отсутствующие имена | `application/service/StatisticsService.java`, `cli/FinancialCommands.java`, `cli/TransactionFilterReader.java` | `integration/ConsoleApplicationIntegrationTest.java#shouldFilterDatesTypesAndCategoryNamesIncludingCommasAndMissingNames`, `application/service/StatisticsServiceTest.java#shouldIncludeTransactionAtLastNanosecondOfFinalDay`, `#shouldFilterByAnySelectedCategory` | VERIFIED | Выборка и баланс разделены, границы включительны |
| AUD-07 | Бюджетные и балансовые оповещения | `core/model/BudgetStatus.java`, `core/model/BalanceStatus.java`, `application/service/NotificationService.java` | `core/model/BudgetStatusTest.java#shouldEvaluateBudgetStatus`, `integration/NotificationIntegrationTest.java#shouldTrackBudgetNotificationLifecycle`, `#shouldTrackBalanceNotificationLifecycle` | VERIFIED | Есть независимые проверки порогов и переходов |
| AUD-08 | Проверка ввода и совместимость денежных значений с хранением | `cli/ConsoleInput.java`, `application/service/WalletMutation.java`, `infrastructure/storage/StorageJson.java` | `integration/ConsoleApplicationIntegrationTest.java#shouldRecoverFromInvalidInputsWithoutCreatingExtraRecords`, `integration/PersistenceIntegrationTest.java#shouldRejectUnsavableChangesBeforeMutationAndPersistNextValidAmount`, отдельный запуск JAR | VERIFIED | Неподдерживаемые команды отклоняются до изменения |
| AUD-09 | Хеши, сохранение и загрузка согласованного снимка | `infrastructure/security/Pbkdf2PasswordHasher.java`, `infrastructure/storage/JsonSnapshotStorage.java`, `infrastructure/storage/JsonUserStorage.java`, `infrastructure/storage/JsonWalletStorage.java` | `integration/AuthenticationIntegrationTest.java#shouldStoreSaltedHashInsteadOfPlainPassword`, `integration/PersistenceIntegrationTest.java#shouldRestoreAllStateAfterRestartAndPersistSubsequentChanges`, `infrastructure/storage/JsonSnapshotStorageTest.java#shouldRejectMalformedPasswordEncodingWhenLoadingOrRecovering` | VERIFIED | User-файлы содержат хеш, кошельки и вывод учётных данных не содержат |
| AUD-10 | Повреждение, полнота снимка, восстановление, блокировка и публикация | `infrastructure/storage/JsonSnapshotStorage.java`, `AtomicFileWriter.java`, `StorageLock.java` в том же пакете | `infrastructure/storage/JsonSnapshotStorageTest.java#shouldFailWholeLoadWhenAnyReferencedFileIsMissingOrInvalid`, `#shouldRejectAnInterruptedFirstSaveOnTheNextOpen`, `#shouldRecoverAfterValidatingPreviousEvenIfCurrentIsDamaged`, `#shouldKeepLastCommitAcrossFailuresBeforePublication`, межпроцессная проверка блокировки и `--recover-previous` | VERIFIED | Локальная файловая система |
| AUD-11 | Импорт и экспорт JSON/CSV, защита назначения, изоляция подготовленного импорта | `application/service/DataExchangeService.java`, `infrastructure/exchange/FileDataExchange.java`, `infrastructure/exchange/WalletCsv.java`, `infrastructure/storage/JsonWalletExchange.java` | `integration/DataExchangeIntegrationTest.java#shouldExportAndRestoreAfterRestartWithoutChangingCredentialsOrBob`, `#shouldRequireSessionKeepImportBoundToItsOwnerAndSupportAnEmptyReplacement`, `infrastructure/exchange/FileDataExchangeTest.java#shouldRejectInvalidDocuments`, `#shouldProtectStorageAndPathsResolvedThroughSymlinks`, `#shouldReplaceOnlyExternalHardLinkEntriesWithoutWritingToProtectedInodes` | VERIFIED | Экспорт не меняет указатель. Импорт применим только в исходном аккаунте |
| AUD-12 | Терминальная статистика и отчёт TXT | `cli/FinancialCommands.java`, `cli/DataExchangeCommands.java`, `infrastructure/exchange/ReportText.java` | `integration/ConsoleApplicationIntegrationTest.java#shouldFilterDatesTypesAndCategoryNamesIncludingCommasAndMissingNames`, `integration/DataExchangeIntegrationTest.java#shouldExportAndRestoreAfterRestartWithoutChangingCredentialsOrBob`, JVM 1 | VERIFIED | Отчёт включает фильтр, предупреждения и отдельный раздел общего состояния |
| AUD-13 | Меню 0–12, справка, отмена и EOF | `cli/ConsoleApplication.java`, `cli/FinancialCommands.java`, `cli/DataExchangeCommands.java`, `cli/TransferCommands.java` | `integration/ConsoleApplicationIntegrationTest.java#shouldFinishOnEofWithoutCommittingIncompleteOperation`, `integration/TransferIntegrationTest.java#shouldLeaveBalancesUntouchedOnEofOrDeclinedConfirmation`, JVM 1–4 | VERIFIED | CLI завершает сеанс и освобождает блокировку |
| AUD-14 | Переводы и атомарность обоих кошельков | `application/service/TransferService.java`, `core/model/Wallet.java`, `cli/TransferCommands.java` | `application/service/TransferServiceTest.java#shouldDebitAndCreditTheSameExactAmountWithOneTimeAndDistinctIds`, `#shouldValidateDetachedWalletsBeforeAnyChangeAndRejectFailureOnEitherSide`, `integration/TransferIntegrationTest.java#shouldFailStopAfterFirstWalletWriteAndKeepOriginalPublishedSnapshot` | VERIFIED | Публикация одного поколения, обе половины перевода восстанавливаются вместе |
| AUD-15 | Границы слоёв, одна сессия, самодостаточный JAR, Java 21 и Maven | `Main.java`, `pom.xml` в корне, production-пакеты | Поиск импортов и полных имён, просмотр composition root, `mvn dependency:tree`, проверка ZIP-оглавления и запуск JAR без classpath | VERIFIED | Внутренние требования проверены, технические формулировки оригинала неизвестны |
| AUD-16 | Устойчивость после отключения питания или на сетевой файловой системе | `infrastructure/storage/AtomicFileWriter.java`, `infrastructure/storage/StorageLock.java` | — | UNVERIFIED | Физические отказы и сетевые файловые системы не входили в проведённые проверки |

## Сквозная проверка JAR

| JVM | Фактический результат |
|---|---|
| 1 | Alice **5999.875**, Bob **1000.00**. Проверены история, категории, бюджеты, оповещения, статистика и три экспорта. 12 опубликованных поколений |
| 2 | Вход прежним паролем. После перевода **1500.125** Alice **4499.750**, Bob **2500.125**. Совпадающие сумма и дата, разные UUID. Бюджеты сохранены, добавлено ровно одно поколение |
| 3 | Дополнительный доход `0.00000000000000000001`, затем импорт CSV после перевода. Alice **4499.750**, Bob **2500.125**. Повреждённый JSON и отказ от корректного JSON оставили `CURRENT` побайтно неизменным. Добавлены только два ожидаемых поколения |
| 4 | Гостевое меню при старте. Оба прежних пароля, балансы, история, бюджеты, категории, оповещения, статистика, справка и EOF проверены. Указатель и оба кошелька сохранились |

Отдельные запуски подтвердили отказ сверхлимитных команд без публикации, блокировку второй JVM и повторное открытие, безопасный отказ запуска с неверным PBKDF2 и явное восстановление предыдущего поколения. Smoke-сценарии использовали синтетические данные и временный каталог.

## Архитектура и рабочее дерево

Проверка импортов и полных имён подтвердила границы core и application. У CLI нет прямых ссылок на файловые реализации. `Main` — единственная точка сборки production, создаёт одну `UserSession` для финансовых сервисов. CLI выполняет проверку ввода и форматирование, суммы рассчитываются в core и application. Вызываемый из CLI порт публикации сохраняет полное поколение через `CURRENT`. Проверено содержимое JAR и его запуск без внешнего classpath. JUnit, JaCoCo, OpenTest4J, тестовые классы и пользовательские данные отсутствуют в артефакте.

Созданы `docs/testing/FINAL_TEST_REPORT.md` и `application/service/WalletMutation.java`. Изменены `pom.xml`, `Main`, `FinanceService`, `BudgetService`, `CategoryService`, `FinancialCommands`, `Pbkdf2PasswordHasher`, `JsonSnapshotStorage` и четыре тестовых файла из таблицы регрессий.

Выполнены `git status --short`, `git diff --stat`, `git diff --check` и отдельная проверка новых файлов через `git diff --no-index --check /dev/null <файл>`. Проверены правила игнорирования каталога `target/` и данных. Коммиты и push не выполнялись.

Предлагаемый commit message — `test: verify final finance workflows and add JaCoCo coverage`.

## Production-diff исправлений

Патч без контекста. Для проверки файла с этим патчем используйте `git apply --check --unidiff-zero`.

```diff
diff --git a/src/main/java/io/github/gratefultolord/finance/Main.java b/src/main/java/io/github/gratefultolord/finance/Main.java
index b90619d..b0fb4c0 100644
--- a/src/main/java/io/github/gratefultolord/finance/Main.java
+++ b/src/main/java/io/github/gratefultolord/finance/Main.java
@@ -6,0 +7 @@ import java.nio.file.Path;
+import io.github.gratefultolord.finance.application.port.WalletStorageValidator;
@@ -44 +45,2 @@ public final class Main {
-            JsonSnapshotStorage storage = new JsonSnapshotStorage(options.directory());
+            JsonSnapshotStorage storage = JsonSnapshotStorage.withPasswordHashValidation(
+                    options.directory(), Pbkdf2PasswordHasher::validateEncoding);
@@ -67,3 +69,4 @@ public final class Main {
-        FinanceService financeService = new FinanceService(session);
-        CategoryService categoryService = new CategoryService(session);
-        BudgetService budgetService = new BudgetService(session);
+        WalletStorageValidator walletValidator = JsonWalletStorage::validateStorable;
+        FinanceService financeService = new FinanceService(session, walletValidator);
+        CategoryService categoryService = new CategoryService(session, walletValidator);
+        BudgetService budgetService = new BudgetService(session, walletValidator);
@@ -74 +77 @@ public final class Main {
-        TransferService transfers = new TransferService(session, repository, JsonWalletStorage::validateStorable);
+        TransferService transfers = new TransferService(session, repository, walletValidator);
diff --git a/src/main/java/io/github/gratefultolord/finance/application/service/BudgetService.java b/src/main/java/io/github/gratefultolord/finance/application/service/BudgetService.java
index fe7a443..40d123e 100644
--- a/src/main/java/io/github/gratefultolord/finance/application/service/BudgetService.java
+++ b/src/main/java/io/github/gratefultolord/finance/application/service/BudgetService.java
@@ -12,0 +13 @@ import io.github.gratefultolord.finance.application.dto.BudgetSummary;
+import io.github.gratefultolord.finance.application.port.WalletStorageValidator;
@@ -19,0 +21 @@ public final class BudgetService {
+    private final WalletMutation mutation;
@@ -21,0 +24,8 @@ public final class BudgetService {
+        this(session, WalletMutation.IN_MEMORY);
+    }
+
+    public BudgetService(UserSession session, WalletStorageValidator validator) {
+        this(session, new WalletMutation(validator));
+    }
+
+    private BudgetService(UserSession session, WalletMutation mutation) {
@@ -22,0 +33 @@ public final class BudgetService {
+        this.mutation = mutation;
@@ -28,2 +39,4 @@ public final class BudgetService {
-        wallet.setBudget(categoryId, limit);
-        return BudgetDto.fromBudget(wallet.findBudgetByCategoryId(categoryId).orElseThrow());
+        return mutation.apply(wallet, candidate -> {
+            candidate.setBudget(categoryId, limit);
+            return BudgetDto.fromBudget(candidate.findBudgetByCategoryId(categoryId).orElseThrow());
+        });
diff --git a/src/main/java/io/github/gratefultolord/finance/application/service/CategoryService.java b/src/main/java/io/github/gratefultolord/finance/application/service/CategoryService.java
index d22bd66..82f2d90 100644
--- a/src/main/java/io/github/gratefultolord/finance/application/service/CategoryService.java
+++ b/src/main/java/io/github/gratefultolord/finance/application/service/CategoryService.java
@@ -9,0 +10 @@ import io.github.gratefultolord.finance.application.dto.CategoryDto;
+import io.github.gratefultolord.finance.application.port.WalletStorageValidator;
@@ -16,0 +18 @@ public final class CategoryService {
+    private final WalletMutation mutation;
@@ -18,0 +21,8 @@ public final class CategoryService {
+        this(session, WalletMutation.IN_MEMORY);
+    }
+
+    public CategoryService(UserSession session, WalletStorageValidator validator) {
+        this(session, new WalletMutation(validator));
+    }
+
+    private CategoryService(UserSession session, WalletMutation mutation) {
@@ -19,0 +30 @@ public final class CategoryService {
+        this.mutation = mutation;
@@ -23 +34 @@ public final class CategoryService {
-        return CategoryDto.fromCategory(requireWallet().createCategory(name, type));
+        return mutation.apply(requireWallet(), candidate -> CategoryDto.fromCategory(candidate.createCategory(name, type)));
@@ -42,2 +53,4 @@ public final class CategoryService {
-        wallet.renameCategory(categoryId, newName);
-        return CategoryDto.fromCategory(wallet.findCategoryById(categoryId).orElseThrow());
+        return mutation.apply(wallet, candidate -> {
+            candidate.renameCategory(categoryId, newName);
+            return CategoryDto.fromCategory(candidate.findCategoryById(categoryId).orElseThrow());
+        });
diff --git a/src/main/java/io/github/gratefultolord/finance/application/service/FinanceService.java b/src/main/java/io/github/gratefultolord/finance/application/service/FinanceService.java
index 45fe736..e15558a 100644
--- a/src/main/java/io/github/gratefultolord/finance/application/service/FinanceService.java
+++ b/src/main/java/io/github/gratefultolord/finance/application/service/FinanceService.java
@@ -7,0 +8 @@ import io.github.gratefultolord.finance.application.dto.FinanceSummary;
+import io.github.gratefultolord.finance.application.port.WalletStorageValidator;
@@ -15,0 +17 @@ public final class FinanceService {
+    private final WalletMutation mutation;
@@ -17,0 +20,8 @@ public final class FinanceService {
+        this(session, WalletMutation.IN_MEMORY);
+    }
+
+    public FinanceService(UserSession session, WalletStorageValidator validator) {
+        this(session, new WalletMutation(validator));
+    }
+
+    private FinanceService(UserSession session, WalletMutation mutation) {
@@ -18,0 +29 @@ public final class FinanceService {
+        this.mutation = mutation;
@@ -41 +52 @@ public final class FinanceService {
-        return wallet.createTransaction(amount, type, category.getId());
+        return mutation.apply(wallet, candidate -> candidate.createTransaction(amount, type, category.getId()));
diff --git a/src/main/java/io/github/gratefultolord/finance/cli/FinancialCommands.java b/src/main/java/io/github/gratefultolord/finance/cli/FinancialCommands.java
index e6edc7f..90f902d 100644
--- a/src/main/java/io/github/gratefultolord/finance/cli/FinancialCommands.java
+++ b/src/main/java/io/github/gratefultolord/finance/cli/FinancialCommands.java
@@ -25,0 +26 @@ import io.github.gratefultolord.finance.application.service.StatisticsService;
+import io.github.gratefultolord.finance.core.exception.StorageException;
@@ -188,0 +190,3 @@ public final class FinancialCommands {
+        } catch (StorageException error) {
+            io.println("Изменение превышает ограничения формата хранения.");
+            return;
@@ -232,0 +237,3 @@ public final class FinancialCommands {
+        } catch (StorageException error) {
+            io.println("Изменение превышает ограничения формата хранения.");
+            return Optional.empty();
@@ -251,0 +259,3 @@ public final class FinancialCommands {
+        } catch (StorageException error) {
+            io.println("Изменение превышает ограничения формата хранения.");
+            return;
@@ -304,0 +315,3 @@ public final class FinancialCommands {
+        } catch (StorageException error) {
+            io.println("Изменение превышает ограничения формата хранения.");
+            return;
@@ -373,0 +387 @@ public final class FinancialCommands {
+                    .map(name -> name.contains(",") ? "«" + name + "»" : name)
diff --git a/src/main/java/io/github/gratefultolord/finance/infrastructure/security/Pbkdf2PasswordHasher.java b/src/main/java/io/github/gratefultolord/finance/infrastructure/security/Pbkdf2PasswordHasher.java
index 146822d..64581d6 100644
--- a/src/main/java/io/github/gratefultolord/finance/infrastructure/security/Pbkdf2PasswordHasher.java
+++ b/src/main/java/io/github/gratefultolord/finance/infrastructure/security/Pbkdf2PasswordHasher.java
@@ -45 +45,17 @@ public final class Pbkdf2PasswordHasher implements PasswordHasher {
-        Objects.requireNonNull(encodedHash, "encodedHash must not be null");
+        Encoding encoding = decodeEncoding(encodedHash);
+        try {
+            byte[] actualKey = deriveKey(password, encoding.salt(), encoding.iterations());
+            try {
+                return MessageDigest.isEqual(encoding.key(), actualKey);
+            } finally {
+                Arrays.fill(actualKey, (byte) 0);
+            }
+        } finally {
+            Arrays.fill(encoding.key(), (byte) 0);
+        }
+    }
+
+    /** Validates stored credentials without deriving a password or exposing the encoded value. */
+    public static void validateEncoding(String encodedHash) {
+        Arrays.fill(decodeEncoding(encodedHash).key(), (byte) 0);
+    }
@@ -46,0 +63,2 @@ public final class Pbkdf2PasswordHasher implements PasswordHasher {
+    private static Encoding decodeEncoding(String encodedHash) {
+        Objects.requireNonNull(encodedHash, "encodedHash must not be null");
@@ -57,11 +75,2 @@ public final class Pbkdf2PasswordHasher implements PasswordHasher {
-        byte[] expectedKey = decodeComponent(parts[3], KEY_LENGTH_BITS / Byte.SIZE, "derived key");
-        try {
-            byte[] actualKey = deriveKey(password, salt, iterations);
-            try {
-                return MessageDigest.isEqual(expectedKey, actualKey);
-            } finally {
-                Arrays.fill(actualKey, (byte) 0);
-            }
-        } finally {
-            Arrays.fill(expectedKey, (byte) 0);
-        }
+        byte[] key = decodeComponent(parts[3], KEY_LENGTH_BITS / Byte.SIZE, "derived key");
+        return new Encoding(iterations, salt, key);
@@ -69,0 +79,2 @@ public final class Pbkdf2PasswordHasher implements PasswordHasher {
+    private record Encoding(int iterations, byte[] salt, byte[] key) { }
+
diff --git a/src/main/java/io/github/gratefultolord/finance/infrastructure/storage/JsonSnapshotStorage.java b/src/main/java/io/github/gratefultolord/finance/infrastructure/storage/JsonSnapshotStorage.java
index 7577b17..19b97c2 100644
--- a/src/main/java/io/github/gratefultolord/finance/infrastructure/storage/JsonSnapshotStorage.java
+++ b/src/main/java/io/github/gratefultolord/finance/infrastructure/storage/JsonSnapshotStorage.java
@@ -31,0 +32,5 @@ public final class JsonSnapshotStorage {
+    private final Consumer<String> validatePasswordHash;
+
+    public static JsonSnapshotStorage withPasswordHashValidation(Path directory, Consumer<String> validator) {
+        return new JsonSnapshotStorage(directory, path -> { }, validator);
+    }
@@ -38,0 +44,4 @@ public final class JsonSnapshotStorage {
+        this(directory, beforeWrite, hash -> { });
+    }
+
+    private JsonSnapshotStorage(Path directory, Consumer<Path> beforeWrite, Consumer<String> validatePasswordHash) {
@@ -42,0 +52 @@ public final class JsonSnapshotStorage {
+        this.validatePasswordHash = Objects.requireNonNull(validatePasswordHash, "validatePasswordHash must not be null");
@@ -92 +102,2 @@ public final class JsonSnapshotStorage {
-        List<UserAccount> accounts = new JsonUserStorage(path.resolve("users.json")).loadRequired();
+        Path accountsFile = path.resolve("users.json");
+        List<UserAccount> accounts = new JsonUserStorage(accountsFile).loadRequired();
@@ -97,0 +109,5 @@ public final class JsonSnapshotStorage {
+            try {
+                validatePasswordHash.accept(account.passwordHash());
+            } catch (IllegalArgumentException error) {
+                throw new StorageException("Invalid password encoding in " + accountsFile);
+            }
diff --git a/src/main/java/io/github/gratefultolord/finance/application/service/WalletMutation.java b/src/main/java/io/github/gratefultolord/finance/application/service/WalletMutation.java
new file mode 100644
index 0000000..c9046f1
--- /dev/null
+++ b/src/main/java/io/github/gratefultolord/finance/application/service/WalletMutation.java
@@ -0,0 +1,30 @@
+package io.github.gratefultolord.finance.application.service;
+
+import java.util.Objects;
+import java.util.function.Function;
+
+import io.github.gratefultolord.finance.application.port.WalletStorageValidator;
+import io.github.gratefultolord.finance.core.model.Wallet;
+
+/** Preflights persistent commands before changing the live wallet. */
+final class WalletMutation {
+    static final WalletMutation IN_MEMORY = new WalletMutation(wallet -> { });
+
+    private final WalletStorageValidator validator;
+
+    WalletMutation(WalletStorageValidator validator) {
+        this.validator = Objects.requireNonNull(validator, "validator must not be null");
+    }
+
+    <T> T apply(Wallet wallet, Function<Wallet, T> operation) {
+        if (this == IN_MEMORY) {
+            return operation.apply(wallet);
+        }
+        Wallet candidate = new Wallet(wallet.getId());
+        candidate.replaceContentsFrom(wallet);
+        T result = operation.apply(candidate);
+        validator.validate(candidate);
+        wallet.replaceContentsFrom(candidate);
+        return result;
+    }
+}
```

## Воспроизведение

```sh
mvn -B clean verify
mvn -B package
mvn -B dependency:tree
mvn -B '-Djunit.jupiter.testclass.order.default=org.junit.jupiter.api.ClassOrderer$Random' \
  '-Djunit.jupiter.testmethod.order.default=org.junit.jupiter.api.MethodOrderer$Random' \
  -Djunit.jupiter.execution.order.random.seed=13 test
```

Скопируйте следующий сценарий в файл Python и запустите его из корня проекта после сборки JAR. Скрипт проверяет временный каталог на локальной файловой системе и удаляет его по завершении.

<details>
<summary>Проверенный сценарий отдельных JVM</summary>

```python
import csv
import json
import os
import select
import subprocess
import tempfile
import time
import zipfile
from decimal import Decimal
from pathlib import Path

jar = Path("target/pf-manager-0.1.0-SNAPSHOT.jar").resolve()
password = "final-audit-test-only"
alice, bob = ["2", "alice", password], ["2", "bob", password]
base = ["java", "-jar", str(jar)]
cmd = base + ["--data-dir", "data"]
stat = ["7", "3", "2020-01-01", "2099-12-31", "0", "1", "", "0"]

with zipfile.ZipFile(jar) as artifact:
    names = artifact.namelist()
    assert "org/apache/commons/csv/CSVParser.class" in names
    assert "com/fasterxml/jackson/databind/ObjectMapper.class" in names
    assert "Main-Class: io.github.gratefultolord.finance.Main" in artifact.read("META-INF/MANIFEST.MF").decode()
    assert not any(n.startswith(("org/junit/", "org/jacoco/", "org/opentest4j/", "data/")) for n in names)
    assert not any(n.endswith("Test.class") for n in names)

def script(lines):
    return ("\n".join(lines)+"\n").encode()

def run(root, lines, result=0, command=cmd):
    proc = subprocess.run(command, cwd=root, input=script(lines) if lines else b"",
                          capture_output=True, timeout=30)
    assert proc.returncode == result, (proc.returncode, proc.stderr.decode())
    output = (proc.stdout+proc.stderr).decode()
    assert password not in output and "pbkdf2-sha256$" not in output
    assert "NoClassDefFoundError" not in output
    return output

def required(output, *needles):
    for needle in needles:
        assert needle in output, needle

def pointer(data):
    return (data / "CURRENT").read_bytes()

def generations(data):
    return len(list((data / "generations").iterdir()))

def state(data):
    path = data / "generations" / json.loads(pointer(data))["currentGeneration"]
    content = (path/"users.json").read_bytes()
    assert password.encode() not in content
    accounts = json.loads(content)["users"]
    result = {}
    for account in accounts:
        wallet_bytes = (path/"wallets"/(account["walletId"]+".json")).read_bytes()
        assert password.encode() not in wallet_bytes and b"passwordHash" not in wallet_bytes
        result[account["username"]] = (account, json.loads(wallet_bytes, parse_float=Decimal))
    return result

def until(proc, marker):
    output = b""
    deadline = time.monotonic() + 30
    while marker.encode() not in output:
        timeout = deadline-time.monotonic()
        assert timeout > 0 and select.select([proc.stdout], [], [], timeout)[0]
        chunk = os.read(proc.stdout.fileno(), 8192)
        assert chunk, "Process ended before checkpoint"
        output += chunk
    return output.decode()

with tempfile.TemporaryDirectory(prefix="pf-manager-13-e2e-") as work:
    root = Path(work)
    data = root/"data"
    (root/"broken.json").write_text('{"private-corrupt-content": ')
    first = run(root, ["1", "Alice", password, password, *alice,
          "5", "2", "Зарплата", "1", "2", "Продукты", "2", "2", "Транспорт", "2", "1", "0",
          "1", "1", "10000", "2", "1", "2500.125", "2", "2", "1500.00",
          "6", "1", "1", "3000", "1", "2", "1000", "2", "0",
          "3", "4", *stat, "8", "11", "1", "initial.json", "2", "initial.csv",
          "5", "2020-01-01", "2099-12-31", "2", "1", "Продукты, Неизвестная", "initial.txt", "0",
          "0", "1", "Bob", password, password, *bob, "1", "да", "Зарплата", "1", "1000", "3", "10"])
    required(first, "Баланс: 5999.875", "Баланс: 1000.00", "Расход | Продукты | 2500.125",
             "Транспорт | Расход | 1500.00", "Продукты | Лимит: 3000.00",
             "Бюджет «Продукты»: Приближение к лимиту", "Бюджет «Транспорт»: Лимит превышен",
             "Работа программы завершена.")
    assert first.count("Файл экспортирован.") == 3
    assert generations(data) == 12
    first_state = state(data)
    assert len(first_state["alice"][1]["transactions"]) == 3
    assert len(first_state["bob"][1]["transactions"]) == 1
    assert json.loads((root/"initial.json").read_bytes())["format"] == "pf-manager-wallet"
    with (root/"initial.csv").open(newline="", encoding="utf-8") as file:
        assert [x["amount"] for x in csv.DictReader(file) if x["recordType"] == "TRANSACTION"] == ["10000","2500.125","1500.00"]
    required((root/"initial.txt").read_text(), "Финансовый результат выборки: -2500.125", "Общий баланс: 5999.875",
             "Предупреждение: категории не найдены: «Неизвестная»")
    print("JVM 1: Alice 5999.875, Bob 1000.00; history, budgets, alerts, stats and JSON/CSV/TXT verified.", flush=True)

    second = run(root, [*alice, "3", "12", "bob", "1500.125", "да", "4", *stat, "6", "2", "0", "8",
             "11", "1", "after.json", "2", "after.csv", "0", "0", *bob, "3", "4", *stat, "10"])
    required(second, "Вы вошли в аккаунт.", "Баланс: 5999.875", "Ваш баланс: 4499.750", "Баланс: 2500.125",
             "Расход | Исходящие переводы | 1500.125", "Доход | Входящие переводы | 1500.125",
             "Исходящие переводы | Расход | 1500.125", "Входящие переводы | Доход | 1500.125",
             "Продукты | Лимит: 3000.00", "Транспорт | Лимит: 1000.00")
    second_state = state(data)
    assert generations(data) == 13
    assert len(second_state["alice"][1]["transactions"]) == 4 and len(second_state["bob"][1]["transactions"]) == 2
    assert first_state["alice"][1]["budgets"] == second_state["alice"][1]["budgets"]
    send, receive = (second_state[name][1]["transactions"][-1] for name in ("alice","bob"))
    assert send["id"] != receive["id"] and send["createdAt"] == receive["createdAt"]
    assert send["amount"] == receive["amount"] == Decimal("1500.125")
    print("JVM 2: re-login, one paired transfer, Alice 4499.750 and Bob 2500.125, original budgets intact.", flush=True)

    with subprocess.Popen(cmd, cwd=root, stdin=subprocess.PIPE, stdout=subprocess.PIPE,
                          stderr=subprocess.PIPE) as proc:
        try:
            proc.stdin.write(script([*alice, "1", "1", "0.00000000000000000001", "11", "4", "after.csv", "да", "0"]))
            proc.stdin.flush()
            prefix = until(proc, "Кошелёк импортирован.")
            published = pointer(data)
            assert generations(data) == 15
            assert state(data) == second_state
            output, error = proc.communicate(script(["11","3","broken.json","3","initial.json","нет","0","3","10"]), timeout=30)
            assert proc.returncode == 0, error.decode()
        finally:
            if proc.poll() is None:
                proc.kill()
                proc.wait()
    third = prefix + output.decode() + error.decode()
    required(third, "Доход добавлен.", "Кошелёк импортирован.", "invalid JSON", "Импорт отменён.",
             "Баланс: 4499.750")
    assert third.count("Кошелёк импортирован.") == 1 and "private-corrupt-content" not in third
    assert password not in third and "pbkdf2-sha256$" not in third and "NoClassDefFoundError" not in third
    assert generations(data) == 15 and pointer(data) == published and state(data) == second_state
    print("JVM 3: additional precise mutation then CSV replace; damaged and declined JSON left CURRENT byte-identical.", flush=True)

    fourth = run(root, [*alice, "3", "4", "5", "1", "0", "6", "2", "0", "8", *stat,
                        "9", "0", *bob, "3", "4", "5", "1", "0", "6", "2", "0", "8", *stat, "9"])
    assert fourth.index("=== Personal Finance Manager ===") < fourth.index("Пользователь: alice")
    assert fourth.count("Вы вошли в аккаунт.") == 2
    required(fourth, "Баланс: 4499.750", "Баланс: 2500.125", "Бюджет «Транспорт»: Лимит превышен",
             "Бюджеты пока не установлены.", "Команда 11 экспортирует", "Команда 12 переводит",
             "Исходящие переводы | Расход | 1500.125", "Входящие переводы | Доход | 1500.125",
             "Работа программы завершена.")
    assert pointer(data) == published and state(data) == second_state
    assert all(first_state[name][0] == second_state[name][0] for name in ("alice","bob"))
    print("JVM 4: both credentials, guest startup, histories, categories, budgets, alerts, stats, help and EOF verified.", flush=True)

    too_long = "1" * 10001
    refused = run(root, [*alice, "1", "1", "0."+"0"*10000+"1", "2", "1", too_long,
                         "6", "1", "1", too_long, "0", "5", "2", "x"*1048577, "2", "0", "3", "10"])
    assert refused.count("Изменение превышает ограничения формата хранения.") == 4
    required(refused, "Баланс: 4499.750", "Работа программы завершена.")
    assert pointer(data) == published and generations(data) == 15
    print("Separate preflight check: oversized transactions, budget and category rejected without publishing.", flush=True)

    with subprocess.Popen(cmd, cwd=root, stdin=subprocess.PIPE, stdout=subprocess.PIPE,
                          stderr=subprocess.PIPE) as holder:
        try:
            until(holder, "=== Personal Finance Manager ===")
            required(run(root, [], result=1), "Хранилище уже используется")
        finally:
            holder.stdin.close()
            assert holder.wait(timeout=10) == 0
    run(root, [])
    assert pointer(data) == published
    print("Separate lock check: a second JVM was rejected while the first held the lock, reopen succeeded.", flush=True)

    # Solely in the temporary fixture, simulate structured account corruption.
    generation = data/"generations"/json.loads(published)["currentGeneration"]
    account_file = generation/"users.json"
    people = json.loads(account_file.read_bytes())
    people["users"][0]["passwordHash"] = "synthetic-corrupted-encoding"
    account_file.write_text(json.dumps(people))
    failure = run(root, [], result=1)
    required(failure, "Invalid password encoding", "users.json")
    assert "synthetic-corrupted-encoding" not in failure and "=== Personal Finance Manager ===" not in failure
    assert "at io.github" not in failure and pointer(data) == published
    recovered = run(root, [], command=cmd+["--recover-previous"])
    required(recovered, "Предыдущий снимок восстановлен.")
    assert json.loads(pointer(data))["currentGeneration"] == json.loads(published)["previousGeneration"]
    assert len(state(data)["alice"][1]["transactions"]) == 5
    print("Separate recovery check: malformed credential stopped startup safely; prior generation explicitly restored.", flush=True)
```

</details>
