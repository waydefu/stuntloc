package dev.stuntloc.copy

/**
 * Seven independent random pools used for the ABOUT humor archive (U17).
 * Order is fixed for display: L, A, B, C, D, E, F.
 */
enum class CopyPool(val code: String) {
    L("L"),
    A("A"),
    B("B"),
    C("C"),
    D("D"),
    E("E"),
    F("F"),
    ;

    val displayTitle: String
        get() = when (this) {
            L -> "原始冷面彩蛋"
            A -> "Android 與相容性"
            B -> "使用聲明與免責"
            C -> "現實世界與地球"
            D -> "開源、財務及精神狀態"
            E -> "程式品質與 AI 開發"
            F -> "公文式廢話"
        }
}

/**
 * One random-pool entry.
 *
 * [text] is the default Taiwan Traditional Chinese deadpan copy; [archiveText] preserves the original archived wording
 * for traceability (identical to [text] when unchanged).
 */
data class PoolCopyEntry(
    val id: String,
    val pool: CopyPool,
    val text: String,
    val archiveText: String = text,
)

/** Fixed, user-selected notice copy item (N01–N09). */
data class FixedNoticeItem(
    val id: String,
    val text: String,
)

/** Fixed humor-panel ingredient row (H01–H08); explicitly labeled as non-telemetry satire. */
data class HumorIngredient(
    val id: String,
    val label: String,
    val value: String,
)

/** Real UI events eligible to display a secondary contextual quip caption (U16 §5). */
enum class QuipContext {
    INITIALIZING,
    SYSTEM_READY,
    IDLE,
    MAP_LOADING,
    MAP_LOAD_FAILED,
    SEARCHING,
    SEARCH_NO_RESULTS,
    COORDINATE_ERROR,
    PERMISSION_DENIED,
    GPX_PARSE_FAILED,
    NETWORK_TIMEOUT,
    SETTINGS_SAVED,
    SETTINGS_RESET,
    UNKNOWN_ERROR,
    RETURN_HOME,
    VERSION_UPDATE,
    LOW_PERFORMANCE,
    OPEN_SOURCE_LICENSE,
}

/** One global contextual quip item (Q01–Q18). */
data class ContextualQuip(
    val id: String,
    val context: QuipContext,
    val text: String,
)

/** Formal notice bullet item shown on the startup notice screen. */
data class NoticeBullet(
    val title: String,
    val body: String,
)

/** Full notice clause item shown on the full-notice overlay. */
data class NoticeClause(
    val index: String,
    val title: String,
    val body: String,
)

/**
 * Single source of truth for all 146 approved V3 copy items (U16 + U17) plus structural notice/about constants.
 */
object CopyCatalog {

    // ── Structural constants (outside the 146 counted items per U17 §2) ──

    const val NOTICE_HEADER = "NOTICE // 001 — 一份沒有人想讀，但仍然需要存在的文件"
    const val NOTICE_DOC_TYPE = "文件類型：使用聲明／地理位置干涉協議。"
    const val NOTICE_LEAD = "在改變座標之前，請先確認現實仍然有效。"
    const val NOTICE_INTRO =
        "StuntLoc 使用 Android 原生模擬定位介面，供定位功能開發及授權測試使用。座標可以變更，使用規範並不會隨之更新。"
    const val NOTICE_FOOTER_CAPTION = "本系統已取得改變測試座標的能力，尚未取得改變現實的授權。"

    val noticeBullets: List<NoticeBullet> = listOf(
        NoticeBullet(
            title = "系統標記：照常保留。",
            body = "Android 提供模擬位置標記；支援相關檢查的 App 仍可辨識。本工具無意與系統規範展開哲學辯論。",
        ),
        NoticeBullet(
            title = "使用權限：不會隨座標轉移。",
            body = "僅限自有或已取得授權的測試環境，不得用來製造不實紀錄或進行未經授權的操作。",
        ),
        NoticeBullet(
            title = "裝置定位：可能受到影響。",
            body = "測試期間可能影響其他 App 的定位。測試結束後請停止模擬服務，並確認手機已恢復正常定位。物理世界不負責替程式收尾。",
        ),
    )

    val fullNoticeClauses: List<NoticeClause> = listOf(
        NoticeClause(
            index = "01",
            title = "工具用途",
            body = "StuntLoc 是開源的 Android 模擬定位測試工具，可用於開發軟體、驗證功能、研究，以及其他已取得授權的測試。",
        ),
        NoticeClause(
            index = "02",
            title = "技術限制",
            body = "本工具使用 Android 內建的模擬定位介面，保留系統的模擬位置標記。不保證所有手機、Android 版本或其他 App 都能正常搭配使用。",
        ),
        NoticeClause(
            index = "03",
            title = "使用規範",
            body = "使用前請確認自己有操作權限，並遵守相關法律、服務條款與管理規定。不要拿本工具製造不實紀錄，或進行未經同意的操作。",
        ),
        NoticeClause(
            index = "04",
            title = "操作風險",
            body = "模擬定位可能影響手機上其他定位功能。測試完請停止模擬服務，並確認手機定位已恢復正常。",
        ),
        NoticeClause(
            index = "05",
            title = "責任與授權",
            body = "本軟體採用 Apache License 2.0 授權。相關保證排除與責任限制，以授權條款及適用法律為準。此為文案提案，非法律審查。",
        ),
    )

    const val ABOUT_HEADER = "STUNTLOC // SYSTEM ARCHIVE"
    const val ABOUT_TITLE = "替身 STUNTLOC"
    const val ABOUT_SUBTITLE = "地理座標模擬系統"
    const val ABOUT_HERO = "世界這麼大，最後還不是兩個 Double。"
    const val ABOUT_BRAND_NOTE_1 = "位置可以是假的，誠實不能。"
    const val ABOUT_BRAND_NOTE_2 = "本系統可以讓你的座標去旅行。至於你本人，請自行想辦法。"
    const val ABOUT_CLOSE_BUTTON = "閱畢，准許運轉"

    const val HUMOR_PANEL_SUBTITLE = "本面板經過嚴格的非科學驗證。"
    const val HUMOR_DISCLAIMER = "工程師吐槽／非實際遙測"

    // ── 111 Random Pool Entries ──

    private val poolL: List<PoolCopyEntry> = listOf(
        PoolCopyEntry("E001", CopyPool.L, "本程式經過精密設計，精密地避開了所有已知問題。"),
        PoolCopyEntry("E002", CopyPool.L, "能跑就先別動，這是工程師的基本禮儀。", "能跑就先別動，這是工程學的基本禮儀。"),
        PoolCopyEntry("E003", CopyPool.L, "本系統不依賴玄學，但開發者不敢保證。"),
        PoolCopyEntry("E004", CopyPool.L, "若程式正常運作，請勿驚動它。", "如果程式正常運作，請勿驚動它。"),
        PoolCopyEntry("E005", CopyPool.L, "本專案沒有技術債，只有尚未到期的技術貸款。"),
        PoolCopyEntry("E006", CopyPool.L, "一切盡在掌控之中，除了例外狀況。"),
        PoolCopyEntry("E007", CopyPool.L, "本系統由矽晶片、咖啡因及不合理的自信驅動。"),
        PoolCopyEntry("E008", CopyPool.L, "本程式的穩定性建立於測試、經驗，以及開發者不願面對現實的勇氣。"),
        PoolCopyEntry("E009", CopyPool.L, "開發者曾試圖理解 Android，後來選擇了尊重。"),
        PoolCopyEntry("E010", CopyPool.L, "本系統經過嚴格測試，測試人員目前情緒穩定。"),
        PoolCopyEntry("E011", CopyPool.L, "我們沒有放棄解決問題，只是暫時接受了它的存在。"),
        PoolCopyEntry("E012", CopyPool.L, "開發者的精神狀態不在本次測試範圍內。"),
        PoolCopyEntry("E013", CopyPool.L, "咖啡因是本專案唯一沒有版本衝突的依賴項。"),
        PoolCopyEntry("E014", CopyPool.L, "本專案遵循敏捷開發，主要體現在開發者迅速崩潰的能力。"),
        PoolCopyEntry("E015", CopyPool.L, "本系統目前運作正常，原因仍在調查中。"),
        PoolCopyEntry("E016", CopyPool.L, "穩定性經過充分驗證，請不要提出新的使用方式。"),
        PoolCopyEntry("E017", CopyPool.L, "所有已知問題均已妥善分類，至於解決則是另一回事。"),
        PoolCopyEntry("E018", CopyPool.L, "本程式不會無故當機，每次當機都有尚未查明的原因。", "本程式不會無故崩潰，每次崩潰都有尚未查明的理由。"),
        PoolCopyEntry("E019", CopyPool.L, "系統已通過測試，現實世界尚未簽署同意書。"),
        PoolCopyEntry("E020", CopyPool.L, "理論上沒有問題。實務上，理論還在接受調查。"),
        PoolCopyEntry("E021", CopyPool.L, "本系統具備高度可靠性，相關證據正在蒐集中。"),
        PoolCopyEntry("E022", CopyPool.L, "今天的最佳實務，是明天的祖傳程式碼。", "今日的最佳實踐，是明日的歷史包袱。"),
        PoolCopyEntry("E023", CopyPool.L, "所謂向下相容，就是對過去的自己持續妥協。"),
        PoolCopyEntry("E024", CopyPool.L, "每一行註解背後，都有一段不願回憶的故事。"),
        PoolCopyEntry("E025", CopyPool.L, "這不是屎山，這是具有歷史價值的地質構造。"),
        PoolCopyEntry("E026", CopyPool.L, "我們尊重每一行舊程式碼，主要是因為不敢刪。"),
        PoolCopyEntry("E027", CopyPool.L, "本專案架構清晰，前提是你沒有打開原始碼。"),
        PoolCopyEntry("E028", CopyPool.L, "重構的目的，是讓下一次重構更加方便。"),
        PoolCopyEntry("E029", CopyPool.L, "本系統採用零信任架構，包含對開發者自身的零信任。", "本專案採用零信任架構，包含對開發者自己的不信任。"),
        PoolCopyEntry("E030", CopyPool.L, "本專案由人工智慧與人工焦慮共同維護。"),
        PoolCopyEntry("E031", CopyPool.L, "多個 AI 已達成共識，至於共識是否正確，仍有待研究。"),
        PoolCopyEntry("E032", CopyPool.L, "程式碼由 AI 生成，技術債由人類繼承。"),
        PoolCopyEntry("E033", CopyPool.L, "本系統消耗了大量 Token，並成功將問題轉化為更多 Token。"),
        PoolCopyEntry("E034", CopyPool.L, "六位 Agent 經過充分討論，決定再開一次會。"),
        PoolCopyEntry("E035", CopyPool.L, "本專案的智慧程度與剩餘額度呈正相關。"),
        PoolCopyEntry("E036", CopyPool.L, "AI 負責思考，人類負責繳帳單。", "AI 負責思考，人類負責看帳單。"),
        PoolCopyEntry("E037", CopyPool.L, "經過多輪交叉審查，目前唯一確定的是還需要審查。"),
        PoolCopyEntry("E038", CopyPool.L, "地球半徑約 6,371 公里，開發者的耐心則相對有限。", "地球半徑約六千三百七十一公里，開發者的耐心則相對有限。"),
        PoolCopyEntry("E039", CopyPool.L, "本系統採用球面幾何，開發過程卻相當曲折。"),
        PoolCopyEntry("E040", CopyPool.L, "座標具有六位小數，人生沒有這麼精確。"),
        PoolCopyEntry("E041", CopyPool.L, "地球已自轉四十多億年，Android 的定位權限仍然令人困惑。", "地球自轉了四十多億年，Android 的定位權限仍然令人困惑。"),
        PoolCopyEntry("E042", CopyPool.L, "本系統成功解決了地理位置問題，尚未解決人生方向問題。"),
        PoolCopyEntry("E043", CopyPool.L, "定位誤差以公尺計算，開發時程誤差以星期計算。", "定位誤差以公尺計算，開發時間誤差以星期計算。"),
        PoolCopyEntry("E044", CopyPool.L, "宇宙仍在膨脹，本專案的待辦事項也是。"),
    )

    private val poolA: List<PoolCopyEntry> = listOf(
        PoolCopyEntry("R2-A01", CopyPool.A, "本系統支援 Android，至於 Android 是否支援本系統，仍須視其心情而定。"),
        PoolCopyEntry("R2-A02", CopyPool.A, "本程式依照官方文件開發。官方文件是否依照實際行為撰寫，不在本專案的控制範圍內。"),
        PoolCopyEntry("R2-A03", CopyPool.A, "不同廠商對 Android 的理解各有特色，開發者已充分領教。"),
        PoolCopyEntry("R2-A04", CopyPool.A, "本系統的相容性建立於科學驗證，以及部分無法以科學解釋的現象。"),
        PoolCopyEntry("R2-A05", CopyPool.A, "本專案原先以跨裝置相容為目標，目前以維持開發者身心健康為優先。"),
        PoolCopyEntry("R2-A06", CopyPool.A, "Android 提供了充分的自由，其中包含讓開發者自行承受痛苦的自由。"),
        PoolCopyEntry("R2-A07", CopyPool.A, "本系統遵循官方建議，官方系統偶爾不遵循自己的建議。"),
        PoolCopyEntry("R2-A08", CopyPool.A, "裝置相容性因廠牌而異，開發者的怨念則具有良好的跨平台相容性。"),
        PoolCopyEntry("R3-A09", CopyPool.A, "Android 的開放性值得肯定，至於各廠商開放了什麼，尚待進一步研究。"),
        PoolCopyEntry("R3-A10", CopyPool.A, "本系統遵循 Android 標準，各廠商亦有各自的 Android 標準。"),
        PoolCopyEntry("R3-A14", CopyPool.A, "系統更新旨在改善使用體驗，開發者不一定屬於使用者的範疇。"),
        PoolCopyEntry("R3-A15", CopyPool.A, "本系統原先預期 Android 會按照文件運作，此假設已列入技術債。"),
        PoolCopyEntry("R3-A16", CopyPool.A, "本程式與部分裝置存在理念上的差異。"),
        PoolCopyEntry("R3-A20", CopyPool.A, "本系統已針對各種合理情況進行設計，部分廠商顯然另有規劃。"),
    )

    private val poolB: List<PoolCopyEntry> = listOf(
        PoolCopyEntry("R2-B06", CopyPool.B, "若您對本文件的存在感到困惑，開發者亦有同感。"),
        PoolCopyEntry("R2-B07", CopyPool.B, "本文件之所以如此詳細，是因為人類的創造力遠超預期。"),
        PoolCopyEntry("R3-B15", CopyPool.B, "本聲明原本只有一行，後來開發者開始考慮人類的可能性。"),
        PoolCopyEntry("R3-B16", CopyPool.B, "本文件已盡可能降低理解門檻，其他門檻請自行克服。"),
        PoolCopyEntry("R3-B20", CopyPool.B, "本工具的使用範圍已明確定義，相關想像力請另行管理。"),
    )

    private val poolC: List<PoolCopyEntry> = listOf(
        PoolCopyEntry("R2-C02", CopyPool.C, "地球具有明確的地理座標，部分人類行為則難以定位。"),
        PoolCopyEntry("R2-C03", CopyPool.C, "宇宙的原始碼尚未公開，因此無法排除上游問題。"),
        PoolCopyEntry("R2-C04", CopyPool.C, "地球仍在正式營運，請勿直接於 Production 環境驗證奇怪的想法。"),
        PoolCopyEntry("R2-C07", CopyPool.C, "地球的維護週期約為數十億年，相關問題可能無法於本次版本修正。"),
        PoolCopyEntry("R3-C10", CopyPool.C, "宇宙的技術文件極為有限，相關研究已持續數千年。"),
        PoolCopyEntry("R3-C11", CopyPool.C, "本系統使用雙精度浮點數描述地球，地球對此壓縮方案尚未表示意見。"),
        PoolCopyEntry("R3-C14", CopyPool.C, "宇宙尚未提供穩定版本與開發版本的區分。"),
        PoolCopyEntry("R3-C18", CopyPool.C, "地球的服務可用性相當優秀，客服品質則有待改善。"),
        PoolCopyEntry("R3-C19", CopyPool.C, "人類已成功建立全球定位系統，至於自身定位，相關研究仍在進行。"),
        PoolCopyEntry("R3-C20", CopyPool.C, "本系統尊重因果律，主要是因為目前沒有替代方案。"),
    )

    private val poolD: List<PoolCopyEntry> = listOf(
        PoolCopyEntry("R2-D01", CopyPool.D, "本專案的主要資產為原始碼，主要負債為開發者的睡眠。"),
        PoolCopyEntry("R2-D02", CopyPool.D, "本軟體採開源模式，財務赤字採封閉模式。"),
        PoolCopyEntry("R2-D03", CopyPool.D, "本專案未設立法務部門，主要是因為其他部門也不存在。"),
        PoolCopyEntry("R2-D04", CopyPool.D, "本專案由多個部門共同維護，各部門目前共用同一名開發者。"),
        PoolCopyEntry("R2-D05", CopyPool.D, "本專案已達成財務上的極簡主義。"),
        PoolCopyEntry("R2-D06", CopyPool.D, "開發預算經過精密計算，結果為零。"),
        PoolCopyEntry("R2-D07", CopyPool.D, "本專案的投資報酬率具有高度研究價值，目前不宜深入研究。"),
        PoolCopyEntry("R2-D08", CopyPool.D, "開發者的耐心採有限資源管理，不保證永久供應。"),
        PoolCopyEntry("R3-D10", CopyPool.D, "本專案採用非營利模式，且在非營利方面取得了顯著成果。"),
        PoolCopyEntry("R3-D12", CopyPool.D, "本專案不存在資金分配不均的問題，因為沒有資金可供分配。"),
        PoolCopyEntry("R3-D13", CopyPool.D, "本專案的員工福利包含自由安排加班時間。"),
        PoolCopyEntry("R3-D14", CopyPool.D, "本專案採扁平化管理，組織架構已扁平至僅剩一人。"),
        PoolCopyEntry("R3-D18", CopyPool.D, "開發者的精神狀態採滾動式調整，暫無穩定版本。"),
        PoolCopyEntry("R3-D20", CopyPool.D, "本專案致力於永續發展，開發者的睡眠不在永續計畫內。"),
    )

    private val poolE: List<PoolCopyEntry> = listOf(
        PoolCopyEntry("R2-E02", CopyPool.E, "本專案的長期規劃包含修正所有短期規劃。"),
        PoolCopyEntry("R2-E03", CopyPool.E, "本程式碼具有良好的可讀性，建議不要深入閱讀。"),
        PoolCopyEntry("R2-E08", CopyPool.E, "AI 已完成問題分析，並產生足夠多的問題供下一個 AI 分析。"),
        PoolCopyEntry("R3-E09", CopyPool.E, "本專案已完成架構現代化，問題亦已同步現代化。"),
        PoolCopyEntry("R3-E11", CopyPool.E, "本專案已移除所有不必要的程式碼，剩餘部分是否必要仍有待確認。"),
        PoolCopyEntry("R3-E12", CopyPool.E, "本程式具備良好的擴充性，尤其適合擴充待辦事項。"),
        PoolCopyEntry("R3-E13", CopyPool.E, "本專案採用自動化測試，以更有效率的方式發現令人沮喪的事實。"),
        PoolCopyEntry("R3-E14", CopyPool.E, "本系統經過多輪最佳化，瓶頸已成功轉移至其他模組。"),
        PoolCopyEntry("R3-E18", CopyPool.E, "多個 Agent 已針對問題提出不同見解，問題對此保持沉默。"),
    )

    private val poolF: List<PoolCopyEntry> = listOf(
        PoolCopyEntry("R2-F01", CopyPool.F, "本文件未能有效改善任何已知問題，但已完成其存在的目的。"),
        PoolCopyEntry("R2-F03", CopyPool.F, "本系統目前不存在重大問題，相關問題尚未完成重大程度的認定。"),
        PoolCopyEntry("R2-F04", CopyPool.F, "本文件所述內容均經文字處理，至於問題本身則尚未處理。"),
        PoolCopyEntry("R2-F06", CopyPool.F, "如無其他問題，代表目前尚未發現其他問題。"),
        PoolCopyEntry("R2-F08", CopyPool.F, "本文件至此結束，對各位造成的閱讀體驗深表遺憾。"),
        PoolCopyEntry("R3-F09", CopyPool.F, "本文件經多次修訂，已成功從一份不必要的文件演變為一份必要的文件。"),
        PoolCopyEntry("R3-F10", CopyPool.F, "經內部調查，目前尚無證據顯示有必要停止調查。"),
        PoolCopyEntry("R3-F11", CopyPool.F, "本專案對未來持審慎樂觀態度，主要體現在審慎的部分。"),
        PoolCopyEntry("R3-F12", CopyPool.F, "相關問題已獲得充分重視，尚未獲得充分處理。"),
        PoolCopyEntry("R3-F13", CopyPool.F, "本次調整旨在改善上次調整所造成的問題。"),
        PoolCopyEntry("R3-F15", CopyPool.F, "本次會議已確認下次會議的必要性，相關議題將於下次會議討論。"),
        PoolCopyEntry("R3-F16", CopyPool.F, "本系統不存在未經處理的已知問題，所有問題均已被移至待辦清單。"),
        PoolCopyEntry("R3-F18", CopyPool.F, "本專案對所有可能發生的情況均有所準備，其中包含毫無準備的情況。"),
        PoolCopyEntry("R3-F19", CopyPool.F, "本次公告未包含任何重大資訊，感謝您投入寶貴時間確認此事。"),
        PoolCopyEntry("R3-F20", CopyPool.F, "本文件的閱讀程序已完成，造成的不必要知識增長敬請見諒。"),
    )

    val randomEntries: List<PoolCopyEntry> = poolL + poolA + poolB + poolC + poolD + poolE + poolF

    val poolsByKind: Map<CopyPool, List<PoolCopyEntry>> = CopyPool.entries.associateWith { pool ->
        randomEntries.filter { it.pool == pool }
    }

    val entriesById: Map<String, PoolCopyEntry> = randomEntries.associateBy { it.id }

    /** Theoretical Cartesian product of one entry per pool, computed dynamically from [poolsByKind]. */
    val theoreticalCombinations: Long = CopyPool.entries.fold(1L) { acc, pool ->
        acc * (poolsByKind[pool]?.size ?: 0).toLong()
    }

    // ── 9 Fixed Notice Selected Items ──

    val fixedNoticeItems: List<FixedNoticeItem> = listOf(
        FixedNoticeItem("N01", "本系統尊重所有 Android 裝置，部分裝置並未給予同等尊重。"),
        FixedNoticeItem("N02", "已閱讀，進入控制台。"),
        FixedNoticeItem("N03", "更多令人清醒的文字"),
        FixedNoticeItem("N04", "如果你堅持要知道為什麼"),
        FixedNoticeItem("N05", "本系統遵循 Android 的設計規範，儘管部分規範的設計動機仍屬未解之謎。"),
        FixedNoticeItem("N06", "本系統已完成與 Android 的相容性調整，開發者尚未完成心理調適。"),
        FixedNoticeItem("N07", "現實世界的 Bug 回報管道尚未公開，開發者對此深表遺憾。"),
        FixedNoticeItem("N08", "本軟體免費提供，開發者付出的精神成本另計。"),
        FixedNoticeItem("N09", "本專案的財務狀況已充分反映開源精神"),
    )

    private val fixedNoticeById: Map<String, FixedNoticeItem> = fixedNoticeItems.associateBy { it.id }

    // ── 8 Humor Ingredients ──

    val humorIngredients: List<HumorIngredient> = listOf(
        HumorIngredient("H01", "人工智慧", "運作中"),
        HumorIngredient("H02", "人工焦慮", "持續累積"),
        HumorIngredient("H03", "技術債", "尚未到期"),
        HumorIngredient("H04", "工程師血壓", "超出量測範圍"),
        HumorIngredient("H05", "剩餘 Token", "不宜公開"),
        HumorIngredient("H06", "穩定運作的原因", "調查中"),
        HumorIngredient("H07", "開發成本", "不堪回首"),
        HumorIngredient("H08", "人生方向", "尚未定位"),
    )

    // ── 18 Global Contextual Quips ──

    val contextualQuips: List<ContextualQuip> = listOf(
        ContextualQuip("Q01", QuipContext.INITIALIZING, "正在組裝一套理論上可以正常運作的系統。"),
        ContextualQuip("Q02", QuipContext.SYSTEM_READY, "初始化成功，原因暫不追究。"),
        ContextualQuip("Q03", QuipContext.IDLE, "目前沒有任務，記憶體仍有工作。"),
        ContextualQuip("Q04", QuipContext.MAP_LOADING, "地球面積較大，載入需要一些時間。"),
        ContextualQuip("Q05", QuipContext.MAP_LOAD_FAILED, "地球暫停營業。"),
        ContextualQuip("Q06", QuipContext.SEARCHING, "正在檢索地球上的可用資料。"),
        ContextualQuip("Q07", QuipContext.SEARCH_NO_RESULTS, "查無此地，地球尚未發表聲明。"),
        ContextualQuip("Q08", QuipContext.COORDINATE_ERROR, "輸入欄位接受座標，不接受發射密碼。"),
        ContextualQuip("Q09", QuipContext.PERMISSION_DENIED, "權限尚未核發，需求已經送達。"),
        ContextualQuip("Q10", QuipContext.GPX_PARSE_FAILED, "檔案似乎有自己的想法，解析器暫不予受理。"),
        ContextualQuip("Q11", QuipContext.NETWORK_TIMEOUT, "對方已讀不回。"),
        ContextualQuip("Q12", QuipContext.SETTINGS_SAVED, "變更已儲存，歷史紀錄不接受口頭撤銷。"),
        ContextualQuip("Q13", QuipContext.SETTINGS_RESET, "回到一切悲劇發生之前。"),
        ContextualQuip("Q14", QuipContext.UNKNOWN_ERROR, "已知資訊：發生了未知錯誤。"),
        ContextualQuip("Q15", QuipContext.RETURN_HOME, "撤回指揮中心。"),
        ContextualQuip("Q16", QuipContext.VERSION_UPDATE, "部分 Bug 已修正，其餘仍在接受觀察。"),
        ContextualQuip("Q17", QuipContext.LOW_PERFORMANCE, "GPU 正在思考人生。"),
        ContextualQuip("Q18", QuipContext.OPEN_SOURCE_LICENSE, "原始碼公開，精神狀態不公開。"),
    )

    private val quipsByContext: Map<QuipContext, ContextualQuip> = contextualQuips.associateBy { it.context }

    val totalCatalogCount: Int
        get() = randomEntries.size + fixedNoticeItems.size + humorIngredients.size + contextualQuips.size

    fun poolEntries(pool: CopyPool): List<PoolCopyEntry> = poolsByKind[pool].orEmpty()

    fun fixedNotice(id: String): FixedNoticeItem =
        fixedNoticeById[id] ?: throw IllegalArgumentException("Unknown fixed notice id: $id")

    fun quip(context: QuipContext): ContextualQuip =
        quipsByContext[context] ?: throw IllegalStateException("Missing quip for context: $context")
}
