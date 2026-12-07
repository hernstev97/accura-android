package app.kiumu.accura.data.local

import androidx.room.withTransaction
import app.kiumu.accura.StevenZone
import app.kiumu.accura.data.AccountInputRequest
import app.kiumu.accura.data.BudgetItemInputRequest
import app.kiumu.accura.data.ConfirmDraftRequest
import app.kiumu.accura.data.ConflictItem
import app.kiumu.accura.data.CsvImportRequest
import app.kiumu.accura.data.CsvImportSummary
import app.kiumu.accura.data.DebtInputRequest
import app.kiumu.accura.data.EditErrorCode
import app.kiumu.accura.data.EditResult
import app.kiumu.accura.data.ErrorKind
import app.kiumu.accura.data.FinanceRepository
import app.kiumu.accura.data.HouseholdMemberInputRequest
import app.kiumu.accura.data.PocketInputRequest
import app.kiumu.accura.data.RecordStandsRequest
import app.kiumu.accura.data.RevolutIngestResult
import app.kiumu.accura.data.StandRecordSummary
import app.kiumu.accura.data.TransactionInputRequest
import app.kiumu.accura.data.UpdateSettingsRequest
import app.kiumu.accura.data.ViewState
import app.kiumu.accura.data.kern.Amortization
import app.kiumu.accura.data.kern.BankAnchorInput
import app.kiumu.accura.data.kern.BudgetItemInput
import app.kiumu.accura.data.kern.CalendarKern
import app.kiumu.accura.data.kern.DebtInput
import app.kiumu.accura.data.kern.EXPORT_FORMAT_VERSION
import app.kiumu.accura.data.kern.ExportAccount
import app.kiumu.accura.data.kern.ExportAccountBalance
import app.kiumu.accura.data.kern.ExportBudgetItem
import app.kiumu.accura.data.kern.ExportCodec
import app.kiumu.accura.data.kern.ExportDebt
import app.kiumu.accura.data.kern.ExportDebtBalance
import app.kiumu.accura.data.kern.ExportHouseholdMember
import app.kiumu.accura.data.kern.ExportMerchantRule
import app.kiumu.accura.data.kern.ExportPocket
import app.kiumu.accura.data.kern.ExportPocketBalance
import app.kiumu.accura.data.kern.ExportSettings
import app.kiumu.accura.data.kern.ExportSnapshot
import app.kiumu.accura.data.kern.ExportTransaction
import app.kiumu.accura.data.kern.FinanceInput
import app.kiumu.accura.data.kern.Fixtures
import app.kiumu.accura.data.kern.HintsKern
import app.kiumu.accura.data.kern.LoanTermsInput
import app.kiumu.accura.data.kern.ParsedRevolutTransaction
import app.kiumu.accura.data.kern.PocketInput
import app.kiumu.accura.data.kern.RevolutNotificationParser
import app.kiumu.accura.data.kern.SpendingKern
import app.kiumu.accura.data.kern.StandInput
import app.kiumu.accura.data.kern.Validation
import app.kiumu.accura.data.kern.Validation.toFailure
import app.kiumu.accura.data.kern.ViewsKern
import app.kiumu.accura.data.kern.AccountInput as KernAccountInput
import app.kiumu.accura.data.model.AccountKind
import app.kiumu.accura.data.model.BudgetKind
import app.kiumu.accura.data.model.BudgetModel
import app.kiumu.accura.data.model.DebtKind
import app.kiumu.accura.data.model.DebtScheduleModel
import app.kiumu.accura.data.model.DebtsModel
import app.kiumu.accura.data.model.EditableAccount
import app.kiumu.accura.data.model.EditableBudgetItem
import app.kiumu.accura.data.model.EditableDebt
import app.kiumu.accura.data.model.EditableDebtStand
import app.kiumu.accura.data.model.EditableHouseholdMember
import app.kiumu.accura.data.model.EditablePocket
import app.kiumu.accura.data.model.EditableRecords
import app.kiumu.accura.data.model.EditableSettings
import app.kiumu.accura.data.model.EditableStand
import app.kiumu.accura.data.model.HintsModel
import app.kiumu.accura.data.model.MerchantRuleView
import app.kiumu.accura.data.model.Necessity
import app.kiumu.accura.data.model.OverviewModel
import app.kiumu.accura.data.model.SpendingModel
import app.kiumu.accura.data.model.TransactionDirection
import app.kiumu.accura.data.model.TransactionSource
import app.kiumu.accura.data.model.TransactionStatus
import app.kiumu.accura.data.model.TransactionView
import app.kiumu.accura.data.model.UpcomingModel
import app.kiumu.accura.data.toViewState
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

class LocalFinanceRepository(
    private val db: AccuraDatabase,
    private val clock: Clock = Clock.system(StevenZone),
    private val allowSampleData: Boolean = false,
) : FinanceRepository {

    private val dao = db.dao()

    override val supportsEdits: Boolean = true

    private data class SnapshotTables(
        val settings: UserSettingsEntity?,
        val accounts: List<AccountEntity>,
        val accountBalances: List<AccountBalanceEntity>,
        val pockets: List<PocketEntity>,
        val pocketBalances: List<PocketBalanceEntity>,
        val budgetItems: List<BudgetItemEntity>,
        val debts: List<DebtEntity>,
        val debtBalances: List<DebtBalanceEntity>,
        val householdMembers: List<HouseholdMemberEntity>,
        val transactions: List<TransactionEntity>,
        val merchantRules: List<MerchantRuleEntity>,
    )

    private val tablesFlow: Flow<SnapshotTables> = combine(
        dao.observeSettings(),
        dao.observeAccounts(),
        dao.observeAccountBalances(),
        dao.observePockets(),
        dao.observePocketBalances(),
        dao.observeBudgetItems(),
        dao.observeDebts(),
        dao.observeDebtBalances(),
        dao.observeHouseholdMembers(),
        dao.observeTransactions(),
        dao.observeMerchantRules(),
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        SnapshotTables(
            settings = values[0] as UserSettingsEntity?,
            accounts = values[1] as List<AccountEntity>,
            accountBalances = values[2] as List<AccountBalanceEntity>,
            pockets = values[3] as List<PocketEntity>,
            pocketBalances = values[4] as List<PocketBalanceEntity>,
            budgetItems = values[5] as List<BudgetItemEntity>,
            debts = values[6] as List<DebtEntity>,
            debtBalances = values[7] as List<DebtBalanceEntity>,
            householdMembers = values[8] as List<HouseholdMemberEntity>,
            transactions = values[9] as List<TransactionEntity>,
            merchantRules = values[10] as List<MerchantRuleEntity>,
        )
    }

    private fun toFinanceInput(tables: SnapshotTables, today: LocalDate): FinanceInput {
        val todayText = today.toString()
        val zone = runCatching { java.time.ZoneId.of(tables.settings?.homeTimeZone ?: "Europe/Berlin") }
            .getOrDefault(StevenZone)

        fun recordedDay(epochMs: Long): LocalDate = Instant.ofEpochMilli(epochMs).atZone(zone).toLocalDate()

        val accountStandById = tables.accountBalances
            .filter { it.day <= todayText }
            .groupBy { it.accountId }
            .mapValues { (_, rows) -> rows.firstOrNull() }

        val pocketStandById = tables.pocketBalances
            .filter { it.day <= todayText }
            .groupBy { it.pocketId }
            .mapValues { (_, rows) -> rows.firstOrNull() }

        val debtStandById = tables.debtBalances
            .filter { it.day <= todayText }
            .groupBy { it.debtId }
            .mapValues { (_, rows) -> rows.firstOrNull() }

        return FinanceInput(
            today = today,
            incomeCents = tables.settings?.monthlyIncomeCents,
            salaryDay = tables.settings?.salaryDay,
            accounts = tables.accounts.map { entity ->
                val latest = accountStandById[entity.id]
                KernAccountInput(
                    id = entity.id,
                    name = entity.name,
                    kind = wireAccountKind(entity.kind),
                    order = entity.sortOrder,
                    active = entity.active,
                    stand = latest?.let {
                        StandInput(
                            day = LocalDate.parse(it.day),
                            cents = it.balanceCents,
                            recordedDay = recordedDay(it.recordedAtEpochMs),
                        )
                    },
                )
            },
            pockets = tables.pockets.map { entity ->
                val latest = pocketStandById[entity.id]
                PocketInput(
                    id = entity.id,
                    accountId = entity.accountId,
                    name = entity.name,
                    order = entity.sortOrder,
                    active = entity.active,
                    stand = latest?.let {
                        StandInput(
                            day = LocalDate.parse(it.day),
                            cents = it.balanceCents,
                            recordedDay = recordedDay(it.recordedAtEpochMs),
                        )
                    },
                )
            },
            budgetItems = tables.budgetItems.map { it.toKernInput() },
            debts = tables.debts.map { entity ->
                val latest = debtStandById[entity.id]
                DebtInput(
                    id = entity.id,
                    lender = entity.lender,
                    kind = wireDebtKind(entity.kind),
                    terms = LoanTermsInput(
                        principalCents = entity.principalCents,
                        nominalRateBps = entity.nominalRateBps,
                        monthlyPaymentCents = entity.monthlyPaymentCents,
                        firstPaymentDay = LocalDate.parse(entity.firstPaymentDay),
                        paymentCount = entity.paymentCount,
                        finalPaymentCents = entity.finalPaymentCents,
                        specialRepaymentYearlyCents = entity.specialRepaymentYearlyCents,
                    ),
                    effectiveRateBps = entity.effectiveRateBps,
                    note = entity.note,
                    order = entity.sortOrder,
                    active = entity.active,
                    anchor = latest?.let {
                        BankAnchorInput(
                            day = LocalDate.parse(it.day),
                            balanceCents = it.balanceCents,
                            payoffQuoteCents = it.payoffQuoteCents,
                            recordedDay = recordedDay(it.recordedAtEpochMs),
                        )
                    },
                )
            },
        )
    }

    override fun overview(today: LocalDate): Flow<ViewState<OverviewModel>> =
        tablesFlow.map { ViewsKern.buildOverview(toFinanceInput(it, today)).toViewState() }
            .catch { emit(ViewState.Error(ErrorKind.UNREADABLE)) }

    override fun budget(today: LocalDate): Flow<ViewState<BudgetModel>> =
        tablesFlow.map { ViewsKern.buildBudget(toFinanceInput(it, today)).toViewState() }
            .catch { emit(ViewState.Error(ErrorKind.UNREADABLE)) }

    override fun debts(today: LocalDate): Flow<ViewState<DebtsModel>> =
        tablesFlow.map { ViewsKern.buildDebts(toFinanceInput(it, today)).toViewState() }
            .catch { emit(ViewState.Error(ErrorKind.UNREADABLE)) }

    override fun upcoming(today: LocalDate): Flow<ViewState<UpcomingModel>> =
        tablesFlow.map { ViewsKern.buildUpcoming(toFinanceInput(it, today)).toViewState() }
            .catch { emit(ViewState.Error(ErrorKind.UNREADABLE)) }

    override fun hints(today: LocalDate): Flow<ViewState<HintsModel>> =
        tablesFlow.map<SnapshotTables, ViewState<HintsModel>> { ViewState.Data(ViewsKern.buildHints(toFinanceInput(it, today))) }
            .catch { emit(ViewState.Error(ErrorKind.UNREADABLE)) }

    override fun spending(month: YearMonth, today: LocalDate): Flow<ViewState<SpendingModel>> =
        tablesFlow.map<SnapshotTables, ViewState<SpendingModel>> { tables ->
            val model = SpendingKern.buildSpending(
                SpendingKern.SpendingInput(
                    today = today,
                    selectedMonth = month,
                    transactions = tables.transactions.map { it.toKernInput() },
                    budgetItems = tables.budgetItems.map { it.toKernInput() },
                ),
            )
            if (model.isEmpty) ViewState.Empty else ViewState.Data(model)
        }.catch { emit(ViewState.Error(ErrorKind.UNREADABLE)) }

    override fun debtSchedule(debtId: String, today: LocalDate): Flow<ViewState<DebtScheduleModel?>> =
        tablesFlow.map<SnapshotTables, ViewState<DebtScheduleModel?>> {
            ViewState.Data(ViewsKern.buildDebtSchedule(toFinanceInput(it, today), debtId))
        }.catch { emit(ViewState.Error(ErrorKind.UNREADABLE)) }

    override fun records(): Flow<EditableRecords> =
        tablesFlow.map { tables ->
            val latestAccountStand = tables.accountBalances.groupBy { it.accountId }.mapValues { (_, r) -> r.firstOrNull() }
            val latestPocketStand = tables.pocketBalances.groupBy { it.pocketId }.mapValues { (_, r) -> r.firstOrNull() }
            val latestDebtStand = tables.debtBalances.groupBy { it.debtId }.mapValues { (_, r) -> r.firstOrNull() }

            EditableRecords(
                settings = tables.settings?.let {
                    EditableSettings(
                        monthlyIncomeCents = it.monthlyIncomeCents,
                        salaryDay = it.salaryDay,
                        homeTimeZone = it.homeTimeZone,
                    )
                },
                accounts = tables.accounts.map { entity ->
                    entity.toEditable(latestAccountStand[entity.id]?.let {
                        EditableStand(LocalDate.parse(it.day), it.balanceCents)
                    })
                },
                pockets = tables.pockets.map { entity ->
                    entity.toEditable(latestPocketStand[entity.id]?.let {
                        EditableStand(LocalDate.parse(it.day), it.balanceCents)
                    })
                },
                budgetItems = tables.budgetItems.map { it.toEditable() },
                debts = tables.debts.map { entity ->
                    entity.toEditable(latestDebtStand[entity.id]?.let {
                        EditableDebtStand(LocalDate.parse(it.day), it.balanceCents, it.payoffQuoteCents)
                    })
                },
                householdMembers = tables.householdMembers.map {
                    EditableHouseholdMember(it.id, it.label, it.dailyKcal, it.active)
                },
                transactions = tables.transactions.map { it.toView() },
                merchantRules = tables.merchantRules.map { it.toView() },
            )
        }

    override suspend fun updateSettings(request: UpdateSettingsRequest): EditResult<Unit> {
        val income = request.monthlyIncomeCents?.let {
            Validation.nonNegativeCents(it, "monthlyIncomeCents").getOrElse { ex ->
                return (ex as Validation.ValidationException).toFailure()
            }
        }
        val salaryDay = Validation.dayOfMonth(request.salaryDay, "salaryDay").getOrElse { ex ->
            return (ex as Validation.ValidationException).toFailure()
        }
        val timeZone = Validation.timeZone(request.homeTimeZone).getOrElse { ex ->
            return (ex as Validation.ValidationException).toFailure()
        }
        return db.withTransaction {
            val existing = dao.getSettings()
            if (request.expected != null && existing != null) {
                val current = EditableSettings(existing.monthlyIncomeCents, existing.salaryDay, existing.homeTimeZone)
                if (current != request.expected) {
                    return@withTransaction conflict("settings", null, "Einstellungen wurden zwischenzeitlich geändert.")
                }
            }
            val nowMs = clock.millis()
            dao.upsertSettings(
                UserSettingsEntity(
                    id = UserSettingsEntity.SINGLETON_ID,
                    homeTimeZone = timeZone,
                    monthlyIncomeCents = income,
                    salaryDay = salaryDay,
                    createdAtEpochMs = existing?.createdAtEpochMs ?: nowMs,
                ),
            )
            EditResult.Success(Unit)
        }
    }

    override suspend fun saveAccount(request: AccountInputRequest): EditResult<String> {
        val name = Validation.requiredText(request.name, "name", Validation.MAX_NAME_LENGTH).getOrElse { ex ->
            return (ex as Validation.ValidationException).toFailure()
        }
        val order = request.order?.let {
            Validation.orderValue(it).getOrElse { ex ->
                return (ex as Validation.ValidationException).toFailure()
            }
        }
        return db.withTransaction {
            ensureSettingsExists()
            val id = request.id ?: UUID.randomUUID().toString()
            val existing = request.id?.let { dao.getAccount(it) }
            if (request.id != null && existing == null) {
                return@withTransaction EditResult.Failure(EditErrorCode.INVALID_ARGUMENT, "id", "Konto nicht gefunden.")
            }
            if (existing != null && request.expected != null) {
                val current = existing.toEditable(null)
                val seen = request.expected.copy(stand = null)
                if (current != seen) {
                    return@withTransaction conflict("account", existing.id, existing.name)
                }
            }
            val sortOrder = order ?: existing?.sortOrder ?: nextOrder(dao.getAccounts().map { it.sortOrder })
            dao.upsertAccount(
                AccountEntity(
                    id = id,
                    name = name,
                    kind = request.kind.wireName(),
                    sortOrder = sortOrder,
                    active = existing?.active ?: true,
                ),
            )
            EditResult.Success(id)
        }
    }

    override suspend fun setAccountActive(
        id: String,
        active: Boolean,
        expected: EditableAccount?,
    ): EditResult<Unit> = db.withTransaction {
        val existing = dao.getAccount(id)
            ?: return@withTransaction EditResult.Failure(EditErrorCode.INVALID_ARGUMENT, "id", "Konto nicht gefunden.")
        if (expected != null && existing.toEditable(null) != expected.copy(stand = null)) {
            return@withTransaction conflict("account", id, existing.name)
        }
        if (!active && dao.countActivePocketsForAccount(id) > 0) {
            return@withTransaction EditResult.Failure(
                EditErrorCode.HAS_ACTIVE_POCKETS,
                "id",
                "Dieses Konto hat noch aktive Pockets. Archiviere oder verschiebe sie zuerst.",
            )
        }
        if (existing.active != active) {
            dao.upsertAccount(existing.copy(active = active))
        }
        EditResult.Success(Unit)
    }

    override suspend fun savePocket(request: PocketInputRequest): EditResult<String> {
        val name = Validation.requiredText(request.name, "name", Validation.MAX_NAME_LENGTH).getOrElse { ex ->
            return (ex as Validation.ValidationException).toFailure()
        }
        val order = request.order?.let {
            Validation.orderValue(it).getOrElse { ex ->
                return (ex as Validation.ValidationException).toFailure()
            }
        }
        return db.withTransaction {
            ensureSettingsExists()
            val account = dao.getAccount(request.accountId)
                ?: return@withTransaction EditResult.Failure(EditErrorCode.INVALID_ARGUMENT, "accountId", "Konto nicht gefunden.")
            if (!account.active) {
                return@withTransaction EditResult.Failure(
                    EditErrorCode.ACCOUNT_ARCHIVED,
                    "accountId",
                    "Ein Pocket kann nur zu einem aktiven Konto gehören.",
                )
            }
            val id = request.id ?: UUID.randomUUID().toString()
            val existing = request.id?.let { dao.getPocket(it) }
            if (request.id != null && existing == null) {
                return@withTransaction EditResult.Failure(EditErrorCode.INVALID_ARGUMENT, "id", "Pocket nicht gefunden.")
            }
            if (existing != null && request.expected != null) {
                if (existing.toEditable(null) != request.expected.copy(stand = null)) {
                    return@withTransaction conflict("pocket", id, existing.name)
                }
            }
            val sortOrder = order ?: existing?.sortOrder ?: nextOrder(dao.getPockets().map { it.sortOrder })
            dao.upsertPocket(
                PocketEntity(
                    id = id,
                    accountId = request.accountId,
                    name = name,
                    sortOrder = sortOrder,
                    active = existing?.active ?: true,
                ),
            )
            EditResult.Success(id)
        }
    }

    override suspend fun setPocketActive(
        id: String,
        active: Boolean,
        expected: EditablePocket?,
    ): EditResult<Unit> = db.withTransaction {
        val existing = dao.getPocket(id)
            ?: return@withTransaction EditResult.Failure(EditErrorCode.INVALID_ARGUMENT, "id", "Pocket nicht gefunden.")
        if (expected != null && existing.toEditable(null) != expected.copy(stand = null)) {
            return@withTransaction conflict("pocket", id, existing.name)
        }
        if (active) {
            val account = dao.getAccount(existing.accountId)
            if (account == null || !account.active) {
                return@withTransaction EditResult.Failure(
                    EditErrorCode.ACCOUNT_ARCHIVED,
                    "accountId",
                    "Das zugehörige Konto ist archiviert. Reaktiviere zuerst das Konto.",
                )
            }
        }
        if (existing.active != active) {
            dao.upsertPocket(existing.copy(active = active))
        }
        EditResult.Success(Unit)
    }

    override suspend fun saveBudgetItem(request: BudgetItemInputRequest): EditResult<String> {
        val label = Validation.requiredText(request.label, "label", Validation.MAX_NAME_LENGTH).getOrElse { ex ->
            return (ex as Validation.ValidationException).toFailure()
        }
        val amount = Validation.nonNegativeCents(request.monthlyAmountCents, "monthlyAmountCents").getOrElse { ex ->
            return (ex as Validation.ValidationException).toFailure()
        }
        val category = Validation.requiredText(request.category, "category", Validation.MAX_CATEGORY_LENGTH).getOrElse { ex ->
            return (ex as Validation.ValidationException).toFailure()
        }
        val dueDay = Validation.dayOfMonth(request.dueDay, "dueDay").getOrElse { ex ->
            return (ex as Validation.ValidationException).toFailure()
        }
        val contractType = Validation.optionalText(request.contractType, "contractType", Validation.MAX_CATEGORY_LENGTH).getOrElse { ex ->
            return (ex as Validation.ValidationException).toFailure()
        }
        val (contractEndDay, noticeDays, noticeMonths) = Validation.validateNotice(
            request.contractEndDay,
            request.noticePeriodDays,
            request.noticePeriodMonths,
        ).getOrElse { ex ->
            return (ex as Validation.ValidationException).toFailure()
        }
        val note = Validation.optionalText(request.note, "note", Validation.MAX_NOTE_LENGTH, allowNewlines = true).getOrElse { ex ->
            return (ex as Validation.ValidationException).toFailure()
        }
        val order = request.order?.let {
            Validation.orderValue(it).getOrElse { ex ->
                return (ex as Validation.ValidationException).toFailure()
            }
        }

        return db.withTransaction {
            ensureSettingsExists()
            val id = request.id ?: UUID.randomUUID().toString()
            val existing = request.id?.let { dao.getBudgetItem(it) }
            if (request.id != null && existing == null) {
                return@withTransaction EditResult.Failure(EditErrorCode.INVALID_ARGUMENT, "id", "Budgetposten nicht gefunden.")
            }
            if (existing != null && request.expected != null && existing.toEditable() != request.expected) {
                return@withTransaction conflict("budgetItem", id, existing.label)
            }
            val sortOrder = order ?: existing?.sortOrder ?: nextOrder(dao.getBudgetItems().map { it.sortOrder })
            dao.upsertBudgetItem(
                BudgetItemEntity(
                    id = id,
                    label = label,
                    monthlyAmountCents = amount,
                    necessity = request.necessity.wireName(),
                    kind = request.kind.wireName(),
                    category = category,
                    dueDay = dueDay,
                    contractType = contractType,
                    contractEndDay = contractEndDay,
                    noticePeriodDays = noticeDays,
                    noticePeriodMonths = noticeMonths,
                    waivedHintAtEpochMs = existing?.waivedHintAtEpochMs,
                    waivedHintFingerprint = existing?.waivedHintFingerprint,
                    note = note,
                    sortOrder = sortOrder,
                    active = existing?.active ?: true,
                ),
            )
            EditResult.Success(id)
        }
    }

    override suspend fun setBudgetItemActive(
        id: String,
        active: Boolean,
        expected: EditableBudgetItem?,
    ): EditResult<Unit> = db.withTransaction {
        val existing = dao.getBudgetItem(id)
            ?: return@withTransaction EditResult.Failure(EditErrorCode.INVALID_ARGUMENT, "id", "Budgetposten nicht gefunden.")
        if (expected != null && existing.toEditable() != expected) {
            return@withTransaction conflict("budgetItem", id, existing.label)
        }
        if (existing.active != active) {
            dao.upsertBudgetItem(existing.copy(active = active))
        }
        EditResult.Success(Unit)
    }

    override suspend fun saveDebt(request: DebtInputRequest): EditResult<String> {
        val lender = Validation.requiredText(request.lender, "lender", Validation.MAX_NAME_LENGTH).getOrElse { ex ->
            return (ex as Validation.ValidationException).toFailure()
        }
        val principal = Validation.nonNegativeCents(request.principalCents, "principalCents").getOrElse { ex ->
            return (ex as Validation.ValidationException).toFailure()
        }
        val payment = Validation.nonNegativeCents(request.monthlyPaymentCents, "monthlyPaymentCents").getOrElse { ex ->
            return (ex as Validation.ValidationException).toFailure()
        }
        if (request.effectiveRateBps !in 0..10_000) {
            return EditResult.Failure(EditErrorCode.INVALID_ARGUMENT, "effectiveRateBps", "Effektivzins muss zwischen 0 und 100 % liegen.")
        }
        val finalPayment = request.finalPaymentCents?.let {
            Validation.nonNegativeCents(it, "finalPaymentCents").getOrElse { ex ->
                return (ex as Validation.ValidationException).toFailure()
            }
        }
        val special = request.specialRepaymentYearlyCents?.let {
            Validation.nonNegativeCents(it, "specialRepaymentYearlyCents").getOrElse { ex ->
                return (ex as Validation.ValidationException).toFailure()
            }
        }
        val terms = LoanTermsInput(
            principalCents = principal,
            nominalRateBps = request.nominalRateBps,
            monthlyPaymentCents = payment,
            firstPaymentDay = request.firstPaymentDay,
            paymentCount = request.paymentCount,
            finalPaymentCents = finalPayment,
            specialRepaymentYearlyCents = special,
        )
        val termIssues = Amortization.validateTerms(terms)
        if (termIssues.isNotEmpty()) {
            return EditResult.Failure(EditErrorCode.INVALID_ARGUMENT, "terms", termIssues.first())
        }
        val note = Validation.optionalText(request.note, "note", Validation.MAX_NOTE_LENGTH, allowNewlines = true).getOrElse { ex ->
            return (ex as Validation.ValidationException).toFailure()
        }
        val order = request.order?.let {
            Validation.orderValue(it).getOrElse { ex ->
                return (ex as Validation.ValidationException).toFailure()
            }
        }

        return db.withTransaction {
            ensureSettingsExists()
            val id = request.id ?: UUID.randomUUID().toString()
            val existing = request.id?.let { dao.getDebt(it) }
            if (request.id != null && existing == null) {
                return@withTransaction EditResult.Failure(EditErrorCode.INVALID_ARGUMENT, "id", "Kredit nicht gefunden.")
            }
            if (existing != null && request.expected != null && existing.toEditable(null) != request.expected.copy(stand = null)) {
                return@withTransaction conflict("debt", id, existing.lender)
            }
            val sortOrder = order ?: existing?.sortOrder ?: nextOrder(dao.getDebts().map { it.sortOrder })
            dao.upsertDebt(
                DebtEntity(
                    id = id,
                    lender = lender,
                    kind = request.kind.wireName(),
                    principalCents = principal,
                    nominalRateBps = request.nominalRateBps,
                    effectiveRateBps = request.effectiveRateBps,
                    monthlyPaymentCents = payment,
                    firstPaymentDay = request.firstPaymentDay.toString(),
                    paymentCount = request.paymentCount,
                    finalPaymentCents = finalPayment,
                    specialRepaymentYearlyCents = special,
                    note = note,
                    sortOrder = sortOrder,
                    active = existing?.active ?: true,
                ),
            )
            EditResult.Success(id)
        }
    }

    override suspend fun setDebtActive(
        id: String,
        active: Boolean,
        expected: EditableDebt?,
    ): EditResult<Unit> = db.withTransaction {
        val existing = dao.getDebt(id)
            ?: return@withTransaction EditResult.Failure(EditErrorCode.INVALID_ARGUMENT, "id", "Kredit nicht gefunden.")
        if (expected != null && existing.toEditable(null) != expected.copy(stand = null)) {
            return@withTransaction conflict("debt", id, existing.lender)
        }
        if (existing.active != active) {
            dao.upsertDebt(existing.copy(active = active))
        }
        EditResult.Success(Unit)
    }

    override suspend fun saveHouseholdMember(request: HouseholdMemberInputRequest): EditResult<String> {
        val label = Validation.requiredText(request.label, "label", Validation.MAX_NAME_LENGTH).getOrElse { ex ->
            return (ex as Validation.ValidationException).toFailure()
        }
        if (request.dailyKcal !in 1..Validation.MAX_KCAL) {
            return EditResult.Failure(EditErrorCode.INVALID_ARGUMENT, "dailyKcal", "Kalorienziel muss zwischen 1 und ${Validation.MAX_KCAL} kcal liegen.")
        }
        return db.withTransaction {
            ensureSettingsExists()
            val id = request.id ?: UUID.randomUUID().toString()
            val existing = request.id?.let { dao.getHouseholdMember(it) }
            if (request.id != null && existing == null) {
                return@withTransaction EditResult.Failure(EditErrorCode.INVALID_ARGUMENT, "id", "Mitglied nicht gefunden.")
            }
            if (existing != null && request.expected != null) {
                val current = EditableHouseholdMember(existing.id, existing.label, existing.dailyKcal, existing.active)
                if (current != request.expected) {
                    return@withTransaction conflict("householdMember", id, existing.label)
                }
            }
            dao.upsertHouseholdMember(
                HouseholdMemberEntity(
                    id = id,
                    label = label,
                    dailyKcal = request.dailyKcal,
                    active = existing?.active ?: true,
                ),
            )
            EditResult.Success(id)
        }
    }

    override suspend fun setHouseholdMemberActive(
        id: String,
        active: Boolean,
        expected: EditableHouseholdMember?,
    ): EditResult<Unit> = db.withTransaction {
        val existing = dao.getHouseholdMember(id)
            ?: return@withTransaction EditResult.Failure(EditErrorCode.INVALID_ARGUMENT, "id", "Mitglied nicht gefunden.")
        if (expected != null) {
            val current = EditableHouseholdMember(existing.id, existing.label, existing.dailyKcal, existing.active)
            if (current != expected) {
                return@withTransaction conflict("householdMember", id, existing.label)
            }
        }
        if (existing.active != active) {
            dao.upsertHouseholdMember(existing.copy(active = active))
        }
        EditResult.Success(Unit)
    }

    /**
     * Atomare Buchung von Konto-, Pocket- und Kreditständen für [RecordStandsRequest.day]:
     * Entweder alle Einträge sind gültig und konfliktfrei, oder nichts wird geschrieben.
     */
    override suspend fun recordStands(request: RecordStandsRequest): EditResult<StandRecordSummary> {
        val currentToday = Instant.ofEpochMilli(clock.millis()).atZone(StevenZone).toLocalDate()
        if (request.day.isAfter(currentToday)) {
            return EditResult.Failure(EditErrorCode.INVALID_ARGUMENT, "day", "Das Datum darf nicht in der Zukunft liegen.")
        }
        if (request.accounts.size > 100 || request.pockets.size > 100 || request.debts.size > 100) {
            return EditResult.Failure(EditErrorCode.INVALID_ARGUMENT, message = "Höchstens 100 Stände je Bereich.")
        }
        if (request.accounts.map { it.id }.distinct().size != request.accounts.size ||
            request.pockets.map { it.id }.distinct().size != request.pockets.size ||
            request.debts.map { it.id }.distinct().size != request.debts.size
        ) {
            return EditResult.Failure(EditErrorCode.INVALID_ARGUMENT, message = "Doppelte Einträge im Durchgang.")
        }

        val dayText = request.day.toString()
        val nowMs = clock.millis()

        return db.withTransaction {
            ensureSettingsExists()
            val conflicts = mutableListOf<ConflictItem>()
            val writes = mutableListOf<suspend () -> Unit>()

            for ((index, entry) in request.accounts.withIndex()) {
                val account = dao.getAccount(entry.id)
                    ?: return@withTransaction EditResult.Failure(EditErrorCode.INVALID_ARGUMENT, "accounts.$index.id", "Konto nicht gefunden.")
                val latest = dao.getLatestAccountBalance(account.id)
                val currentStand = latest?.let { EditableStand(LocalDate.parse(it.day), it.balanceCents) }
                if (entry.expected != null && entry.expected != currentStand) {
                    conflicts += ConflictItem("accountStand", account.id, account.name)
                    continue
                }
                if (latest != null && latest.day > dayText) {
                    return@withTransaction EditResult.Failure(
                        EditErrorCode.DATE_CONFLICT,
                        "accounts.$index",
                        "Für ${account.name} gibt es bereits einen neueren Stand.",
                    )
                }
                val newCents = if (entry.unchanged) {
                    latest?.balanceCents
                        ?: return@withTransaction EditResult.Failure(EditErrorCode.INVALID_ARGUMENT, "accounts.$index", "Ohne bisherigen Stand ist „Unverändert“ nicht möglich.")
                } else {
                    val cents = entry.balanceCents
                        ?: return@withTransaction EditResult.Failure(EditErrorCode.INVALID_ARGUMENT, "accounts.$index.balanceCents", "Betrag fehlt.")
                    Validation.signedCents(cents, "accounts.$index.balanceCents").getOrElse { ex ->
                        return@withTransaction (ex as Validation.ValidationException).toFailure()
                    }
                }
                val sameDayRow = dao.getAccountBalanceForDay(account.id, dayText)
                writes += {
                    dao.upsertAccountBalance(
                        AccountBalanceEntity(
                            id = sameDayRow?.id ?: 0L,
                            accountId = account.id,
                            day = dayText,
                            balanceCents = newCents,
                            recordedAtEpochMs = nowMs,
                        ),
                    )
                }
            }

            for ((index, entry) in request.pockets.withIndex()) {
                val pocket = dao.getPocket(entry.id)
                    ?: return@withTransaction EditResult.Failure(EditErrorCode.INVALID_ARGUMENT, "pockets.$index.id", "Pocket nicht gefunden.")
                val latest = dao.getLatestPocketBalance(pocket.id)
                val currentStand = latest?.let { EditableStand(LocalDate.parse(it.day), it.balanceCents) }
                if (entry.expected != null && entry.expected != currentStand) {
                    conflicts += ConflictItem("pocketStand", pocket.id, pocket.name)
                    continue
                }
                if (latest != null && latest.day > dayText) {
                    return@withTransaction EditResult.Failure(
                        EditErrorCode.DATE_CONFLICT,
                        "pockets.$index",
                        "Für ${pocket.name} gibt es bereits einen neueren Stand.",
                    )
                }
                val newCents = if (entry.unchanged) {
                    latest?.balanceCents
                        ?: return@withTransaction EditResult.Failure(EditErrorCode.INVALID_ARGUMENT, "pockets.$index", "Ohne bisherigen Stand ist „Unverändert“ nicht möglich.")
                } else {
                    val cents = entry.balanceCents
                        ?: return@withTransaction EditResult.Failure(EditErrorCode.INVALID_ARGUMENT, "pockets.$index.balanceCents", "Betrag fehlt.")
                    Validation.signedCents(cents, "pockets.$index.balanceCents").getOrElse { ex ->
                        return@withTransaction (ex as Validation.ValidationException).toFailure()
                    }
                }
                val sameDayRow = dao.getPocketBalanceForDay(pocket.id, dayText)
                writes += {
                    dao.upsertPocketBalance(
                        PocketBalanceEntity(
                            id = sameDayRow?.id ?: 0L,
                            pocketId = pocket.id,
                            day = dayText,
                            balanceCents = newCents,
                            recordedAtEpochMs = nowMs,
                        ),
                    )
                }
            }

            for ((index, entry) in request.debts.withIndex()) {
                val debt = dao.getDebt(entry.id)
                    ?: return@withTransaction EditResult.Failure(EditErrorCode.INVALID_ARGUMENT, "debts.$index.id", "Kredit nicht gefunden.")
                val balanceCents = Validation.nonNegativeCents(entry.balanceCents, "debts.$index.balanceCents").getOrElse { ex ->
                    return@withTransaction (ex as Validation.ValidationException).toFailure()
                }
                val payoffCents = entry.payoffQuoteCents?.let {
                    Validation.nonNegativeCents(it, "debts.$index.payoffQuoteCents").getOrElse { ex ->
                        return@withTransaction (ex as Validation.ValidationException).toFailure()
                    }
                }
                val latest = dao.getLatestDebtBalance(debt.id)
                val currentStand = latest?.let { EditableDebtStand(LocalDate.parse(it.day), it.balanceCents, it.payoffQuoteCents) }
                if (entry.expected != null && entry.expected != currentStand) {
                    conflicts += ConflictItem("debtStand", debt.id, debt.lender)
                    continue
                }
                if (latest != null && latest.day > dayText) {
                    return@withTransaction EditResult.Failure(
                        EditErrorCode.DATE_CONFLICT,
                        "debts.$index",
                        "Für ${debt.lender} gibt es bereits einen neueren Stand.",
                    )
                }
                val sameDayRow = dao.getDebtBalanceForDay(debt.id, dayText)
                writes += {
                    dao.upsertDebtBalance(
                        DebtBalanceEntity(
                            id = sameDayRow?.id ?: 0L,
                            debtId = debt.id,
                            day = dayText,
                            balanceCents = balanceCents,
                            payoffQuoteCents = payoffCents,
                            recordedAtEpochMs = nowMs,
                        ),
                    )
                }
            }

            if (conflicts.isNotEmpty()) {
                return@withTransaction EditResult.Failure(
                    code = EditErrorCode.CONFLICT,
                    message = "Ein oder mehrere Stände haben sich zwischenzeitlich geändert.",
                    conflicts = conflicts,
                )
            }
            for (write in writes) write()
            EditResult.Success(StandRecordSummary(request.day, writes.size))
        }
    }

    override suspend fun setHintWaived(
        budgetItemId: String,
        waived: Boolean,
        expectedFingerprint: String?,
    ): EditResult<Unit> = db.withTransaction {
        val existing = dao.getBudgetItem(budgetItemId)
            ?: return@withTransaction EditResult.Failure(EditErrorCode.INVALID_ARGUMENT, "budgetItemId", "Budgetposten nicht gefunden.")
        val currentFp = HintsKern.hintFingerprint(existing.toKernInput())
        if (expectedFingerprint != null && expectedFingerprint != currentFp) {
            return@withTransaction conflict("budgetItem", budgetItemId, existing.label)
        }
        dao.updateBudgetItem(
            if (waived) {
                existing.copy(waivedHintAtEpochMs = clock.millis(), waivedHintFingerprint = currentFp)
            } else {
                existing.copy(waivedHintAtEpochMs = null, waivedHintFingerprint = null)
            },
        )
        EditResult.Success(Unit)
    }

    override suspend fun saveTransaction(request: TransactionInputRequest): EditResult<String> {
        val currentToday = Instant.ofEpochMilli(clock.millis()).atZone(StevenZone).toLocalDate()
        if (request.day.isAfter(currentToday)) {
            return EditResult.Failure(EditErrorCode.INVALID_ARGUMENT, "day", "Das Datum darf nicht in der Zukunft liegen.")
        }
        val amount = Validation.positiveCents(request.amountCents, "amountCents").getOrElse { ex ->
            return (ex as Validation.ValidationException).toFailure()
        }
        val merchant = Validation.requiredText(request.merchant, "merchant", Validation.MAX_NAME_LENGTH).getOrElse { ex ->
            return (ex as Validation.ValidationException).toFailure()
        }
        val category = Validation.requiredText(request.category, "category", Validation.MAX_CATEGORY_LENGTH).getOrElse { ex ->
            return (ex as Validation.ValidationException).toFailure()
        }
        val accountId = Validation.optionalText(request.accountId, "accountId", 128).getOrElse { ex ->
            return (ex as Validation.ValidationException).toFailure()
        }
        val note = Validation.optionalText(request.note, "note", Validation.MAX_NOTE_LENGTH, allowNewlines = true).getOrElse { ex ->
            return (ex as Validation.ValidationException).toFailure()
        }

        return db.withTransaction {
            ensureSettingsExists()
            if (accountId != null && dao.getAccount(accountId) == null) {
                return@withTransaction EditResult.Failure(EditErrorCode.INVALID_ARGUMENT, "accountId", "Konto nicht gefunden.")
            }
            val id = request.id ?: UUID.randomUUID().toString()
            val existing = request.id?.let { dao.getTransaction(it) }
            if (request.id != null && existing == null) {
                return@withTransaction EditResult.Failure(EditErrorCode.INVALID_ARGUMENT, "id", "Buchung nicht gefunden.")
            }
            if (existing != null && request.expected != null && existing.toView() != request.expected) {
                return@withTransaction conflict("transaction", id, existing.merchant)
            }
            val nowMs = clock.millis()
            val ts = request.timestampMillis ?: existing?.timestampMillis ?: nowMs
            val dedupeHash = existing?.dedupeHash ?: when (request.source) {
                TransactionSource.REVOLUT_PUSH -> RevolutNotificationParser.computeDedupeHash(
                    merchant = merchant,
                    amountCents = amount,
                    direction = request.direction,
                    timestampMillis = ts,
                )
                TransactionSource.MANUAL, TransactionSource.CSV -> "manual:$id"
            }
            dao.upsertTransaction(
                TransactionEntity(
                    id = id,
                    amountCents = amount,
                    direction = request.direction.wireName(),
                    merchant = merchant,
                    category = category,
                    day = request.day.toString(),
                    timestampMillis = ts,
                    source = (existing?.let { wireTransactionSource(it.source) } ?: request.source).wireName(),
                    status = request.status.wireName(),
                    dedupeHash = dedupeHash,
                    accountId = accountId,
                    note = note,
                ),
            )
            if (request.saveMerchantRule) {
                upsertRuleInternal(merchant, category, request.direction, nowMs)
            }
            EditResult.Success(id)
        }
    }

    override suspend fun confirmTransactionDraft(request: ConfirmDraftRequest): EditResult<Unit> {
        val category = Validation.requiredText(request.category, "category", Validation.MAX_CATEGORY_LENGTH).getOrElse { ex ->
            return (ex as Validation.ValidationException).toFailure()
        }
        val merchantOverride = request.merchant?.let {
            Validation.requiredText(it, "merchant", Validation.MAX_NAME_LENGTH).getOrElse { ex ->
                return (ex as Validation.ValidationException).toFailure()
            }
        }
        return db.withTransaction {
            val existing = dao.getTransaction(request.transactionId)
                ?: return@withTransaction EditResult.Failure(EditErrorCode.INVALID_ARGUMENT, "transactionId", "Buchung nicht gefunden.")
            val finalMerchant = merchantOverride ?: existing.merchant
            val finalDirection = request.direction ?: wireTransactionDirection(existing.direction)
            dao.upsertTransaction(
                existing.copy(
                    merchant = finalMerchant,
                    category = category,
                    direction = finalDirection.wireName(),
                    status = TransactionStatus.CONFIRMED.wireName(),
                ),
            )
            if (request.saveMerchantRule) {
                upsertRuleInternal(finalMerchant, category, finalDirection, clock.millis())
            }
            EditResult.Success(Unit)
        }
    }

    override suspend fun setTransactionStatus(
        id: String,
        status: TransactionStatus,
        expected: TransactionView?,
    ): EditResult<Unit> = db.withTransaction {
        val existing = dao.getTransaction(id)
            ?: return@withTransaction EditResult.Failure(EditErrorCode.INVALID_ARGUMENT, "id", "Buchung nicht gefunden.")
        if (expected != null && existing.toView() != expected) {
            return@withTransaction conflict("transaction", id, existing.merchant)
        }
        if (existing.status != status.wireName()) {
            dao.upsertTransaction(existing.copy(status = status.wireName()))
        }
        EditResult.Success(Unit)
    }

    override suspend fun ingestRevolutDraft(parsed: ParsedRevolutTransaction): EditResult<RevolutIngestResult> {
        val amount = Validation.positiveCents(parsed.amountCents, "amountCents").getOrElse { ex ->
            return (ex as Validation.ValidationException).toFailure()
        }
        val merchant = Validation.requiredText(parsed.merchant, "merchant", Validation.MAX_NAME_LENGTH).getOrElse { ex ->
            return (ex as Validation.ValidationException).toFailure()
        }
        val dedupe = Validation.requiredText(parsed.dedupeHash, "dedupeHash", 128).getOrElse { ex ->
            return (ex as Validation.ValidationException).toFailure()
        }
        return db.withTransaction {
            ensureSettingsExists()
            val existing = dao.getTransactionByDedupeHash(dedupe)
            if (existing != null) {
                return@withTransaction EditResult.Success(RevolutIngestResult(existing.id, inserted = false))
            }
            val rules = dao.getMerchantRules().map { it.toKernInput() }
            val suggestedCategory = SpendingKern.suggestCategoryForNotification(merchant, parsed.direction, rules)
            val id = UUID.randomUUID().toString()
            val rowId = dao.insertTransactionIgnore(
                TransactionEntity(
                    id = id,
                    amountCents = amount,
                    direction = parsed.direction.wireName(),
                    merchant = merchant,
                    category = suggestedCategory,
                    day = parsed.day.toString(),
                    timestampMillis = parsed.timestampMillis,
                    source = TransactionSource.REVOLUT_PUSH.wireName(),
                    status = TransactionStatus.DRAFT.wireName(),
                    dedupeHash = dedupe,
                    accountId = null,
                    note = null,
                ),
            )
            if (rowId == -1L) {
                val winner = dao.getTransactionByDedupeHash(dedupe)
                EditResult.Success(RevolutIngestResult(winner?.id, inserted = false))
            } else {
                EditResult.Success(RevolutIngestResult(id, inserted = true))
            }
        }
    }

    override suspend fun importCsvTransactions(request: CsvImportRequest): EditResult<CsvImportSummary> {
        if (request.items.isEmpty()) {
            return EditResult.Success(CsvImportSummary(insertedCount = 0, skippedDuplicateCount = 0))
        }
        val currentToday = Instant.ofEpochMilli(clock.millis()).atZone(StevenZone).toLocalDate()
        val nowMs = clock.millis()
        val validated = request.items.mapIndexed { idx, item ->
            if (item.day.isAfter(currentToday)) {
                return EditResult.Failure(EditErrorCode.INVALID_ARGUMENT, "items.$idx.day", "Das Datum darf nicht in der Zukunft liegen.")
            }
            val amount = Validation.positiveCents(item.amountCents, "items.$idx.amountCents").getOrElse { ex ->
                return (ex as Validation.ValidationException).toFailure()
            }
            val merchant = Validation.requiredText(item.merchant, "items.$idx.merchant", Validation.MAX_NAME_LENGTH).getOrElse { ex ->
                return (ex as Validation.ValidationException).toFailure()
            }
            val category = Validation.requiredText(item.category, "items.$idx.category", Validation.MAX_CATEGORY_LENGTH).getOrElse { ex ->
                return (ex as Validation.ValidationException).toFailure()
            }
            val dedupe = Validation.requiredText(item.dedupeHash, "items.$idx.dedupeHash", 128).getOrElse { ex ->
                return (ex as Validation.ValidationException).toFailure()
            }
            val accountId = Validation.optionalText(item.accountId, "items.$idx.accountId", 128).getOrElse { ex ->
                return (ex as Validation.ValidationException).toFailure()
            }
            val note = Validation.optionalText(item.note, "items.$idx.note", Validation.MAX_NOTE_LENGTH, allowNewlines = true).getOrElse { ex ->
                return (ex as Validation.ValidationException).toFailure()
            }
            item.copy(
                amountCents = amount,
                merchant = merchant,
                category = category,
                dedupeHash = dedupe,
                accountId = accountId,
                note = note,
            )
        }

        return db.withTransaction {
            ensureSettingsExists()
            val accountIds = dao.getAccounts().map { it.id }.toSet()
            for ((idx, item) in validated.withIndex()) {
                if (item.accountId != null && item.accountId !in accountIds) {
                    return@withTransaction EditResult.Failure(
                        EditErrorCode.INVALID_ARGUMENT,
                        "items.$idx.accountId",
                        "Konto nicht gefunden.",
                    )
                }
            }
            var inserted = 0
            var skipped = 0
            for (item in validated) {
                val id = UUID.randomUUID().toString()
                val rowId = dao.insertTransactionIgnore(
                    TransactionEntity(
                        id = id,
                        amountCents = item.amountCents,
                        direction = item.direction.wireName(),
                        merchant = item.merchant,
                        category = item.category,
                        day = item.day.toString(),
                        timestampMillis = item.timestampMillis,
                        source = TransactionSource.CSV.wireName(),
                        status = item.status.wireName(),
                        dedupeHash = item.dedupeHash,
                        accountId = item.accountId,
                        note = item.note,
                    ),
                )
                if (rowId == -1L) {
                    skipped++
                } else {
                    inserted++
                    if (request.saveMerchantRules) {
                        upsertRuleInternal(item.merchant, item.category, item.direction, nowMs)
                    }
                }
            }
            EditResult.Success(CsvImportSummary(insertedCount = inserted, skippedDuplicateCount = skipped))
        }
    }

    private suspend fun upsertRuleInternal(
        merchant: String,
        category: String,
        direction: TransactionDirection,
        nowMs: Long,
    ) {
        val pattern = SpendingKern.normalizeMerchantPattern(merchant)
        if (pattern.isEmpty()) return
        dao.upsertMerchantRule(
            MerchantRuleEntity(
                merchantPattern = pattern,
                category = category,
                direction = direction.wireName(),
                updatedAtEpochMs = nowMs,
            ),
        )
    }

    override suspend fun exportJson(): EditResult<String> = runCatching {
        val snapshot = db.withTransaction {
            val settings = dao.getSettings()
            val accounts = dao.getAccounts()
            val accountBalances = dao.getAccountBalances()
            val pockets = dao.getPockets()
            val pocketBalances = dao.getPocketBalances()
            val budgetItems = dao.getBudgetItems()
            val debts = dao.getDebts()
            val debtBalances = dao.getDebtBalances()
            val members = dao.getHouseholdMembers()
            val transactions = dao.getTransactions()
            val merchantRules = dao.getMerchantRules()

            ExportSnapshot(
                formatVersion = EXPORT_FORMAT_VERSION,
                settings = settings?.let {
                    ExportSettings(
                        monthlyIncomeCents = it.monthlyIncomeCents,
                        salaryDay = it.salaryDay,
                        homeTimeZone = it.homeTimeZone,
                        createdAt = it.createdAtEpochMs,
                    )
                },
                accounts = accounts.map { ExportAccount(it.id, it.name, wireAccountKind(it.kind), it.sortOrder, it.active) },
                accountBalances = accountBalances.map {
                    ExportAccountBalance(it.accountId, LocalDate.parse(it.day), it.balanceCents, it.recordedAtEpochMs)
                },
                pockets = pockets.map { ExportPocket(it.id, it.accountId, it.name, it.sortOrder, it.active) },
                pocketBalances = pocketBalances.map {
                    ExportPocketBalance(it.pocketId, LocalDate.parse(it.day), it.balanceCents, it.recordedAtEpochMs)
                },
                budgetItems = budgetItems.map {
                    ExportBudgetItem(
                        id = it.id,
                        label = it.label,
                        monthlyAmountCents = it.monthlyAmountCents,
                        necessity = wireNecessity(it.necessity),
                        kind = wireBudgetKind(it.kind),
                        category = it.category,
                        dueDay = it.dueDay,
                        contractType = it.contractType,
                        contractEndDay = it.contractEndDay,
                        noticePeriodDays = it.noticePeriodDays,
                        noticePeriodMonths = it.noticePeriodMonths,
                        note = it.note,
                        waivedHintAt = it.waivedHintAtEpochMs,
                        waivedHintFingerprint = it.waivedHintFingerprint,
                        order = it.sortOrder,
                        active = it.active,
                    )
                },
                debts = debts.map {
                    ExportDebt(
                        id = it.id,
                        lender = it.lender,
                        kind = wireDebtKind(it.kind),
                        principalCents = it.principalCents,
                        nominalRateBps = it.nominalRateBps,
                        effectiveRateBps = it.effectiveRateBps,
                        monthlyPaymentCents = it.monthlyPaymentCents,
                        firstPaymentDay = LocalDate.parse(it.firstPaymentDay),
                        paymentCount = it.paymentCount,
                        finalPaymentCents = it.finalPaymentCents,
                        specialRepaymentYearlyCents = it.specialRepaymentYearlyCents,
                        note = it.note,
                        order = it.sortOrder,
                        active = it.active,
                    )
                },
                debtBalances = debtBalances.map {
                    ExportDebtBalance(it.debtId, LocalDate.parse(it.day), it.balanceCents, it.payoffQuoteCents, it.recordedAtEpochMs)
                },
                householdMembers = members.map { ExportHouseholdMember(it.id, it.label, it.dailyKcal, it.active) },
                transactions = transactions.map {
                    ExportTransaction(
                        id = it.id,
                        amountCents = it.amountCents,
                        direction = wireTransactionDirection(it.direction),
                        merchant = it.merchant,
                        category = it.category,
                        day = LocalDate.parse(it.day),
                        timestampMillis = it.timestampMillis,
                        source = wireTransactionSource(it.source),
                        status = wireTransactionStatus(it.status),
                        dedupeHash = it.dedupeHash,
                        accountId = it.accountId,
                        note = it.note,
                    )
                },
                merchantRules = merchantRules.map {
                    ExportMerchantRule(
                        merchantPattern = it.merchantPattern,
                        category = it.category,
                        direction = wireTransactionDirection(it.direction),
                        updatedAtEpochMs = it.updatedAtEpochMs,
                    )
                },
            )
        }
        ExportCodec.encode(snapshot)
    }.fold(
        onSuccess = { EditResult.Success(it) },
        onFailure = { EditResult.Failure(EditErrorCode.UNKNOWN, message = "Export fehlgeschlagen.") },
    )

    override suspend fun importJson(json: String): EditResult<Unit> {
        val snapshot = ExportCodec.decode(json).getOrElse { error ->
            return when (error) {
                is Validation.ValidationException -> error.toFailure()
                is ExportCodec.ParseException -> EditResult.Failure(
                    EditErrorCode.INVALID_ARGUMENT,
                    field = "file",
                    message = "Die Sicherungsdatei ist beschädigt oder hat kein gültiges accura-Format.",
                )
                else -> EditResult.Failure(
                    EditErrorCode.INVALID_ARGUMENT,
                    field = "file",
                    message = "Die Sicherungsdatei konnte nicht gelesen werden.",
                )
            }
        }
        return runCatching {
            dao.replaceAllData(
                settings = snapshot.settings?.let {
                    UserSettingsEntity(
                        id = UserSettingsEntity.SINGLETON_ID,
                        homeTimeZone = it.homeTimeZone,
                        monthlyIncomeCents = it.monthlyIncomeCents,
                        salaryDay = it.salaryDay,
                        createdAtEpochMs = it.createdAt,
                    )
                },
                accounts = snapshot.accounts.map { AccountEntity(it.id, it.name, it.kind.wireName(), it.order, it.active) },
                accountBalances = snapshot.accountBalances.map {
                    AccountBalanceEntity(accountId = it.accountId, day = it.day.toString(), balanceCents = it.balanceCents, recordedAtEpochMs = it.recordedAt)
                },
                pockets = snapshot.pockets.map { PocketEntity(it.id, it.accountId, it.name, it.order, it.active) },
                pocketBalances = snapshot.pocketBalances.map {
                    PocketBalanceEntity(pocketId = it.pocketId, day = it.day.toString(), balanceCents = it.balanceCents, recordedAtEpochMs = it.recordedAt)
                },
                budgetItems = snapshot.budgetItems.map {
                    BudgetItemEntity(
                        id = it.id,
                        label = it.label,
                        monthlyAmountCents = it.monthlyAmountCents,
                        necessity = it.necessity.wireName(),
                        kind = it.kind.wireName(),
                        category = it.category,
                        dueDay = it.dueDay,
                        contractType = it.contractType,
                        contractEndDay = it.contractEndDay,
                        noticePeriodDays = it.noticePeriodDays,
                        noticePeriodMonths = it.noticePeriodMonths,
                        waivedHintAtEpochMs = it.waivedHintAt,
                        waivedHintFingerprint = it.waivedHintFingerprint,
                        note = it.note,
                        sortOrder = it.order,
                        active = it.active,
                    )
                },
                debts = snapshot.debts.map {
                    DebtEntity(
                        id = it.id,
                        lender = it.lender,
                        kind = it.kind.wireName(),
                        principalCents = it.principalCents,
                        nominalRateBps = it.nominalRateBps,
                        effectiveRateBps = it.effectiveRateBps,
                        monthlyPaymentCents = it.monthlyPaymentCents,
                        firstPaymentDay = it.firstPaymentDay.toString(),
                        paymentCount = it.paymentCount,
                        finalPaymentCents = it.finalPaymentCents,
                        specialRepaymentYearlyCents = it.specialRepaymentYearlyCents,
                        note = it.note,
                        sortOrder = it.order,
                        active = it.active,
                    )
                },
                debtBalances = snapshot.debtBalances.map {
                    DebtBalanceEntity(debtId = it.debtId, day = it.day.toString(), balanceCents = it.balanceCents, payoffQuoteCents = it.payoffQuoteCents, recordedAtEpochMs = it.recordedAt)
                },
                householdMembers = snapshot.householdMembers.map { HouseholdMemberEntity(it.id, it.label, it.dailyKcal, it.active) },
                transactions = snapshot.transactions.map {
                    TransactionEntity(
                        id = it.id,
                        amountCents = it.amountCents,
                        direction = it.direction.wireName(),
                        merchant = it.merchant,
                        category = it.category,
                        day = it.day.toString(),
                        timestampMillis = it.timestampMillis,
                        source = it.source.wireName(),
                        status = it.status.wireName(),
                        dedupeHash = it.dedupeHash,
                        accountId = it.accountId,
                        note = it.note,
                    )
                },
                merchantRules = snapshot.merchantRules.map {
                    MerchantRuleEntity(
                        merchantPattern = it.merchantPattern,
                        category = it.category,
                        direction = it.direction.wireName(),
                        updatedAtEpochMs = it.updatedAtEpochMs,
                    )
                },
            )
        }.fold(
            onSuccess = { EditResult.Success(Unit) },
            onFailure = { EditResult.Failure(EditErrorCode.INVALID_ARGUMENT, message = "Import fehlgeschlagen.") },
        )
    }

    override suspend fun loadSampleData(today: LocalDate): EditResult<Unit> {
        if (!allowSampleData) {
            return EditResult.Failure(EditErrorCode.INVALID_ARGUMENT, message = "Beispieldaten sind im Release-Build deaktiviert.")
        }
        val sample = Fixtures.liveSampleInput(today)
        val nowMs = clock.millis()
        val zone = StevenZone

        fun dayToEpochMs(day: LocalDate): Long = day.atStartOfDay(zone).toInstant().toEpochMilli()

        dao.replaceAllData(
            settings = UserSettingsEntity(
                id = UserSettingsEntity.SINGLETON_ID,
                homeTimeZone = StevenZone.id,
                monthlyIncomeCents = sample.incomeCents,
                salaryDay = sample.salaryDay,
                createdAtEpochMs = nowMs,
            ),
            accounts = sample.accounts.map { AccountEntity(it.id, it.name, it.kind.wireName(), it.order, it.active) },
            accountBalances = sample.accounts.mapNotNull { acc ->
                acc.stand?.let {
                    AccountBalanceEntity(
                        accountId = acc.id,
                        day = it.day.toString(),
                        balanceCents = it.cents,
                        recordedAtEpochMs = dayToEpochMs(it.recordedDay ?: it.day),
                    )
                }
            },
            pockets = sample.pockets.map { PocketEntity(it.id, it.accountId, it.name, it.order, it.active) },
            pocketBalances = sample.pockets.mapNotNull { pocket ->
                pocket.stand?.let {
                    PocketBalanceEntity(
                        pocketId = pocket.id,
                        day = it.day.toString(),
                        balanceCents = it.cents,
                        recordedAtEpochMs = dayToEpochMs(it.recordedDay ?: it.day),
                    )
                }
            },
            budgetItems = sample.budgetItems.map { item ->
                BudgetItemEntity(
                    id = item.id,
                    label = item.label,
                    monthlyAmountCents = item.monthlyAmountCents,
                    necessity = item.necessity.wireName(),
                    kind = item.kind.wireName(),
                    category = item.category,
                    dueDay = item.dueDay,
                    contractType = item.contractType,
                    contractEndDay = item.contractEndDay,
                    noticePeriodDays = item.noticePeriodDays,
                    noticePeriodMonths = item.noticePeriodMonths,
                    waivedHintAtEpochMs = null,
                    waivedHintFingerprint = item.waivedHintFingerprint,
                    note = null,
                    sortOrder = item.order,
                    active = item.active,
                )
            },
            debts = sample.debts.map { debt ->
                DebtEntity(
                    id = debt.id,
                    lender = debt.lender,
                    kind = debt.kind.wireName(),
                    principalCents = debt.terms.principalCents,
                    nominalRateBps = debt.terms.nominalRateBps,
                    effectiveRateBps = debt.effectiveRateBps,
                    monthlyPaymentCents = debt.terms.monthlyPaymentCents,
                    firstPaymentDay = debt.terms.firstPaymentDay.toString(),
                    paymentCount = debt.terms.paymentCount,
                    finalPaymentCents = debt.terms.finalPaymentCents,
                    specialRepaymentYearlyCents = debt.terms.specialRepaymentYearlyCents,
                    note = debt.note,
                    sortOrder = debt.order,
                    active = debt.active,
                )
            },
            debtBalances = sample.debts.mapNotNull { debt ->
                debt.anchor?.let {
                    DebtBalanceEntity(
                        debtId = debt.id,
                        day = it.day.toString(),
                        balanceCents = it.balanceCents,
                        payoffQuoteCents = it.payoffQuoteCents,
                        recordedAtEpochMs = dayToEpochMs(it.recordedDay ?: it.day),
                    )
                }
            },
            householdMembers = listOf(
                HouseholdMemberEntity(id = "member-1", label = "Person 1", dailyKcal = 2_200, active = true),
            ),
            transactions = Fixtures.liveSampleTransactions(today).map {
                TransactionEntity(
                    id = it.id,
                    amountCents = it.amountCents,
                    direction = it.direction.wireName(),
                    merchant = it.merchant,
                    category = it.category,
                    day = it.day.toString(),
                    timestampMillis = it.timestampMillis,
                    source = it.source.wireName(),
                    status = it.status.wireName(),
                    dedupeHash = it.dedupeHash,
                    accountId = it.accountId,
                    note = it.note,
                )
            },
            merchantRules = Fixtures.liveSampleMerchantRules(today).map {
                MerchantRuleEntity(
                    merchantPattern = it.merchantPattern,
                    category = it.category,
                    direction = it.direction.wireName(),
                    updatedAtEpochMs = it.updatedAtEpochMs,
                )
            },
        )
        return EditResult.Success(Unit)
    }

    override suspend fun clearAllData(): EditResult<Unit> {
        dao.clearAllData()
        return EditResult.Success(Unit)
    }

    private suspend fun ensureSettingsExists() {
        if (dao.getSettings() == null) {
            dao.upsertSettings(
                UserSettingsEntity(
                    id = UserSettingsEntity.SINGLETON_ID,
                    homeTimeZone = StevenZone.id,
                    monthlyIncomeCents = null,
                    salaryDay = null,
                    createdAtEpochMs = clock.millis(),
                ),
            )
        }
    }

    private fun nextOrder(existingOrders: List<Int>): Int =
        ((existingOrders.maxOrNull() ?: 0) + 1).coerceAtMost(Validation.MAX_ORDER)

    private fun conflict(entity: String, id: String?, description: String): EditResult.Failure =
        EditResult.Failure(
            code = EditErrorCode.CONFLICT,
            message = "Daten wurden zwischenzeitlich geändert.",
            conflicts = listOf(ConflictItem(entity, id, description)),
        )
}

private fun BudgetItemEntity.toKernInput(): BudgetItemInput = BudgetItemInput(
    id = id,
    label = label,
    monthlyAmountCents = monthlyAmountCents,
    necessity = wireNecessity(necessity),
    kind = wireBudgetKind(kind),
    category = category,
    dueDay = dueDay,
    contractType = contractType,
    contractEndDay = contractEndDay,
    noticePeriodDays = noticePeriodDays,
    noticePeriodMonths = noticePeriodMonths,
    waivedHintFingerprint = waivedHintFingerprint,
    order = sortOrder,
    active = active,
)

private fun AccountEntity.toEditable(stand: EditableStand?): EditableAccount =
    EditableAccount(id, name, wireAccountKind(kind), sortOrder, active, stand)

private fun PocketEntity.toEditable(stand: EditableStand?): EditablePocket =
    EditablePocket(id, accountId, name, sortOrder, active, stand)

private fun BudgetItemEntity.toEditable(): EditableBudgetItem = EditableBudgetItem(
    id = id,
    label = label,
    monthlyAmountCents = monthlyAmountCents,
    necessity = wireNecessity(necessity),
    kind = wireBudgetKind(kind),
    category = category,
    dueDay = dueDay,
    contractType = contractType,
    contractEndDay = contractEndDay,
    noticePeriodDays = noticePeriodDays,
    noticePeriodMonths = noticePeriodMonths,
    note = note,
    waivedHintAtEpochMs = waivedHintAtEpochMs,
    waivedHintFingerprint = waivedHintFingerprint,
    order = sortOrder,
    active = active,
)

private fun DebtEntity.toEditable(stand: EditableDebtStand?): EditableDebt = EditableDebt(
    id = id,
    lender = lender,
    kind = wireDebtKind(kind),
    principalCents = principalCents,
    nominalRateBps = nominalRateBps,
    effectiveRateBps = effectiveRateBps,
    monthlyPaymentCents = monthlyPaymentCents,
    firstPaymentDay = LocalDate.parse(firstPaymentDay),
    paymentCount = paymentCount,
    finalPaymentCents = finalPaymentCents,
    specialRepaymentYearlyCents = specialRepaymentYearlyCents,
    note = note,
    order = sortOrder,
    active = active,
    stand = stand,
)

private fun AccountKind.wireName(): String = when (this) {
    AccountKind.BANK -> "bank"
    AccountKind.WALLET -> "wallet"
    AccountKind.CASH -> "cash"
}

private fun wireAccountKind(raw: String): AccountKind = when (raw) {
    "wallet" -> AccountKind.WALLET
    "cash" -> AccountKind.CASH
    else -> AccountKind.BANK
}

private fun Necessity.wireName(): String = when (this) {
    Necessity.ESSENTIAL -> "essential"
    Necessity.NECESSARY -> "necessary"
    Necessity.WORTHWHILE -> "worthwhile"
    Necessity.OPTIONAL -> "optional"
    Necessity.UNNECESSARY -> "unnecessary"
}

private fun wireNecessity(raw: String): Necessity = when (raw) {
    "essential" -> Necessity.ESSENTIAL
    "necessary" -> Necessity.NECESSARY
    "worthwhile" -> Necessity.WORTHWHILE
    "optional" -> Necessity.OPTIONAL
    else -> Necessity.UNNECESSARY
}

private fun BudgetKind.wireName(): String = when (this) {
    BudgetKind.EXPENSE -> "expense"
    BudgetKind.RESERVE -> "reserve"
}

private fun wireBudgetKind(raw: String): BudgetKind = when (raw) {
    "reserve" -> BudgetKind.RESERVE
    else -> BudgetKind.EXPENSE
}

private fun DebtKind.wireName(): String = when (this) {
    DebtKind.LOAN -> "loan"
    DebtKind.INSTALLMENT -> "installment"
}

private fun wireDebtKind(raw: String): DebtKind = when (raw) {
    "installment" -> DebtKind.INSTALLMENT
    else -> DebtKind.LOAN
}

private fun TransactionEntity.toKernInput(): SpendingKern.TransactionInput = SpendingKern.TransactionInput(
    id = id,
    amountCents = amountCents,
    direction = wireTransactionDirection(direction),
    merchant = merchant,
    category = category,
    day = LocalDate.parse(day),
    timestampMillis = timestampMillis,
    source = wireTransactionSource(source),
    status = wireTransactionStatus(status),
    dedupeHash = dedupeHash,
    accountId = accountId,
    note = note,
)

private fun TransactionEntity.toView(): TransactionView = TransactionView(
    id = id,
    amountCents = amountCents,
    direction = wireTransactionDirection(direction),
    merchant = merchant,
    category = category,
    day = LocalDate.parse(day),
    timestampMillis = timestampMillis,
    source = wireTransactionSource(source),
    status = wireTransactionStatus(status),
    dedupeHash = dedupeHash,
    accountId = accountId,
    note = note,
)

private fun MerchantRuleEntity.toKernInput(): SpendingKern.MerchantRuleInput = SpendingKern.MerchantRuleInput(
    merchantPattern = merchantPattern,
    category = category,
    direction = wireTransactionDirection(direction),
    updatedAtEpochMs = updatedAtEpochMs,
)

private fun MerchantRuleEntity.toView(): MerchantRuleView = MerchantRuleView(
    merchantPattern = merchantPattern,
    category = category,
    direction = wireTransactionDirection(direction),
    updatedAtEpochMs = updatedAtEpochMs,
)

private fun TransactionDirection.wireName(): String = when (this) {
    TransactionDirection.EXPENSE -> "EXPENSE"
    TransactionDirection.INCOME -> "INCOME"
}

private fun wireTransactionDirection(raw: String): TransactionDirection = when (raw) {
    "INCOME" -> TransactionDirection.INCOME
    else -> TransactionDirection.EXPENSE
}

private fun TransactionSource.wireName(): String = when (this) {
    TransactionSource.MANUAL -> "MANUAL"
    TransactionSource.REVOLUT_PUSH -> "REVOLUT_PUSH"
    TransactionSource.CSV -> "CSV"
}

private fun wireTransactionSource(raw: String): TransactionSource = when (raw) {
    "REVOLUT_PUSH" -> TransactionSource.REVOLUT_PUSH
    "CSV" -> TransactionSource.CSV
    else -> TransactionSource.MANUAL
}

private fun TransactionStatus.wireName(): String = when (this) {
    TransactionStatus.DRAFT -> "DRAFT"
    TransactionStatus.CONFIRMED -> "CONFIRMED"
    TransactionStatus.DISMISSED -> "DISMISSED"
}

private fun wireTransactionStatus(raw: String): TransactionStatus = when (raw) {
    "DRAFT" -> TransactionStatus.DRAFT
    "DISMISSED" -> TransactionStatus.DISMISSED
    else -> TransactionStatus.CONFIRMED
}
