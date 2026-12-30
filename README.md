# Trackly

极简、流畅、私密的个人记账 App（Android）。

- **快**：点 + → 输金额 → 点分类 → 完成。键盘支持 `12+8.5` 这样的加减。
- **静**：中性底色加一个靛蓝品牌色；动效全部用弹簧曲线，只用来表达操作反馈和页面之间的关系。
- **私**：数据只存在手机上，没有账号、没有广告，也**不申请网络权限**。

## 功能（v0.1）

| 模块 | 内容 |
|---|---|
| 记一笔 | 支出 / 收入 / 转账；数字键盘（加减运算、退格、长按清空、再记一笔）；选分类后可再点子分类（可当场新建）；日期、账户、备注；编辑和删除 |
| 明细 | 月份切换；支出、收入、结余汇总（数字逐位滚动）；预算进度；按天吸顶分组；左滑露出删除键，点按钮才删除，可撤销 |
| 日历 | 底部第二个页签；每天显示当天的支出和收入合计，左右滑动翻月；点一天看当天的记录（同样可以左滑删除），点 + 补记到选中的那天 |
| 统计 | 周 / 月 / 年（每周从周一或周日开始，可设置）、支出 / 收入；动画环形图（可点选扇区）；分类排行（可点进看明细）；趋势柱状图 |
| 分类 | 预置支出和收入分类，每个分类带一组常用子分类；可新增、改名、换图标和颜色、归档；子分类可增删改 |
| 资产 | 多账户及实时余额；净资产 = 资产 − 负债；账户详情；转账；归档 |
| 预算 | 月度总预算和分类预算；剩余金额和日均可用；跨过 80% 或 100% 时提醒 |
| 自动记账 | 无障碍实时识别微信、支付宝的付款成功页，通知里一键「记下」或点开修改，没处理的留在首页「待确认」；微信给个人转账后自动截一次结果页来识别；截图识别（从截图预览分享给「Trackly 记账」，或在记账页右上角识别），可补记旧账；按商户关键词推荐分类，并记住你的选择；附近已有同金额记录时提示可能重复 |
| 隐私与数据 | 应用锁（指纹 / 面容 / 锁屏密码，可设锁定时机）；最近任务中隐藏内容；JSON 完整备份与恢复（恢复前自动留安全副本）；CSV 导出（Excel 直接打开） |
| 其他 | 深色模式、动态取色、收支配色切换（红收绿支 / 绿收红支）、简体中文和英文、长按桌面图标“记一笔” |

## 技术栈

Kotlin · Jetpack Compose（Material 3）· Room · DataStore · Koin · Navigation Compose（类型安全路由）· kotlinx.serialization · androidx.biometric · ML Kit 中文文字识别（离线，打包在安装包里）。图表用 Compose Canvas 自绘。

- 金额一律用 `Long` 按“分”存储，不使用浮点数。
- 账户余额由流水实时计算，不单独存储。
- 数据库 schema 导出到 `app/schemas/`。以后改表必须写 Migration 并补迁移测试，**不要**使用破坏性迁移。

## 目录结构

```
app/src/main/java/com/trackly/app/
├─ core/model          枚举、设置模型
├─ core/database       Room 实体、DAO、预置数据
├─ core/data           Repository、预算提醒、全局消息
├─ core/designsystem   主题（色彩 / 字体 / 形状 / 动效规范）与通用组件（滚动金额、键盘、图表…）
├─ core/util           金额算式、金额格式化、日期区间、月历排版、统计分组、预算计算
├─ feature/            home · calendar · editor · stats · accounts · budget · categories · capture · settings · lock · backup
└─ navigation          路由、NavHost、底部导航
```

## 构建与运行

需要 JDK 17 及以上和 Android SDK（compileSdk 37.2，首次构建会自动下载缺少的组件）。

```powershell
.\gradlew.bat assembleDebug          # 构建 debug 包：app/build/outputs/apk/debug/
.\gradlew.bat installDebug           # 安装到已连接的手机（需开启 USB 调试）
.\gradlew.bat testDebugUnitTest      # 单元测试 + Robolectric 测试（不需要设备）
.\gradlew.bat recordRoborazziDebug   # 在 JVM 上运行并截图：app/build/outputs/roborazzi/
.\gradlew.bat assembleRelease        # release 包（开启 R8 压缩）
```

> Windows 上如果 Gradle 报 `Unable to establish loopback connection`，是临时目录里的 Unix 域套接字连接失败。
> 换一个临时目录即可，例如 `$env:JAVA_TOOL_OPTIONS = "-Djdk.net.unixdomain.tmpdir=$PWD\.tmp"`（先建好 `.tmp` 目录）。
> 用 Android Studio 构建时一般不需要。

**流畅度请以真机上的 release 包为准**，debug 包本身会明显偏卡。用 adb 刚装好的包在手机空闲充电、
系统完成后台编译之前是解释执行的，同样会偏卡；想立刻看到真实效果，运行
`adb shell cmd package compile -m speed-profile -f com.trackly.app` 后重新打开应用。

## 自动记账的权限与设置

| 能力 | 需要什么 | 说明 |
|---|---|---|
| 无障碍实时识别 | 用户在系统设置里手动开启 Trackly 的无障碍服务 | 只接收微信（`com.tencent.mm`）和支付宝（`com.eg.android.AlipayGphone`）的窗口事件，由系统按 `packageNames` 强制执行；不点击、不输入；不写日志、不保存页面原文 |
| 识别微信转账 | 同一个无障碍服务的截屏能力（`canTakeScreenshot`，Android 11+），可在「自动记账」里关掉 | 微信不给读转账页面的文字，所以转完账后截一次结果页这一个窗口（Android 14 以下只能截整个屏幕），在手机上识别后立即回收，不保存。不截输密码的弹窗。认不出时改为弹提醒，点开是填好时间和微信账户的记账页 |
| 确认通知 | 通知权限（Android 13+） | 锁屏上只显示「识别到一笔付款」，不露出金额和商户 |
| 截图识别 | 不需要权限 | 系统照片选择器或分享；ML Kit 离线模型，无需谷歌服务。深色截图先反色；原样、灰度加对比度、放大三种处理各识别一遍后按位置投票（每张约 0.4 秒） |

- 网络权限（`INTERNET`）仍然在 Manifest 合并时被移除，所以识别到的内容不会离开手机。ML Kit 自带的统计上报组件会带进 `ACCESS_NETWORK_STATE`（只能查看是否联网，不能收发数据），它的后台任务在 Android 14 上缺了这个权限会报错，所以保留；没有 `INTERNET`，它什么也发不出去。
- 通过安装包（非应用商店）安装时，Android 13 起无障碍开关可能是灰色的：打开「应用信息 → 右上角 ⋮ → 允许受限制的设置」后再开启。
- ColorOS 等系统可能在后台杀掉进程，之后系统不会自动重连无障碍服务（`dumpsys accessibility` 里显示在 Crashed services）。「我的 → 自动记账」会显示「没在运行」：在无障碍设置里把服务关掉再打开，并在应用信息 → 耗电管理里允许 Trackly 自启动和后台运行。重新安装（升级）也会让系统重新连上。
- 开发时别在开着无障碍服务的手机上 `am force-stop` Trackly：会让系统断开服务。
- 微信的原生页面读不到文字：节点没有类名、标成看不到、也没有子节点，连事件带来的来源节点也是这样（2026-12 在微信 8.0.80 上实测：首页、钱包、转账的几个页面）。没找到公开说明，从现象看是微信自己遮的，不是系统拦的。网页（账单详情）和轻应用（App 调起的付款页）例外：它们外层的容器读不到，但事件的来源节点是正常的，所以服务从最近几个事件的来源节点往上找到能找到的最外层，再从那里往下读。
- 微信给个人转账只能靠页面切换的先后判断（`TransferFlow`）：转账页 `RemittanceUI` → 付款弹窗（混淆过的类名，实测是 `k2`）→ 结果页 `UIPageFragmentActivity`。结果页的类名是通用容器，钱包也用它，所以必须看顺序。微信改版后类名可能变，变了就不会触发截屏，也不会误截。
- ColorOS 的「支付保护」（`com.coloros.securepay`）在微信付款时会扫描，发现 Trackly 开着无障碍服务就在状态栏弹风险提示。实测它只提醒，不会断开服务。
- 美团等 App 调起的微信支付是微信的「轻应用」页面（`WxaLiteAppTransparentLiteUI`）：文字写在给读屏软件的描述里，金额是念出来的说法（「46点8 0元」），按钮后面带「按钮，单指双击即可执行」这类提示，读取时先换成「46.80元」并去掉提示（`AccessibilityText`）。
- ColorOS 在微信切到前台时偶尔会把 Trackly 冻结 2～3 秒（logcat 里 `OplusHansManager : enter FF ... frzUids` 包含 Trackly 的 uid），这期间的页面事件会在解冻后一起送到。支付结果页会停留，一般不受影响。
- 微信、支付宝改版后页面文字可能变化。解析规则集中在 `core/capture/PaymentPageParser.kt` 的关键词表里；「我的 → 自动记账 → 识别诊断」可以查看收到的页面事件（含来源节点）、每次读到的文字、当时的窗口列表、节点结构和处理结果（只在内存里保留最近 40 次）。
- 截图识别的原生库只打包 `arm64-v8a` 和 `armeabi-v7a`，并压缩存放（`useLegacyPackaging`）：安装包约 12.6 MB，不压缩时约 22 MB。

## 正式签名（发布前）

没有配置签名时，release 包会使用 debug 签名，方便在自己手机上体验。正式发布前：

1. 生成签名密钥，**妥善保管，丢失后无法更新已发布的 App**：
   ```powershell
   keytool -genkeypair -v -keystore trackly-release.jks -alias trackly -keyalg RSA -keysize 4096 -validity 10000
   ```
2. 在项目根目录创建 `keystore.properties`（已在 .gitignore 中，不会提交）：
   ```properties
   storeFile=trackly-release.jks
   storePassword=你的密码
   keyAlias=trackly
   keyPassword=你的密码
   ```
3. 运行 `.\gradlew.bat assembleRelease`。

applicationId 目前是 `com.trackly.app`，正式发布前可以修改（同时修改 `app/src/main/res/xml/shortcuts.xml` 里的 `targetPackage`）。

## 路线图

统计按子分类拆分 · 一张账单列表截图识别多笔 · 搜索与筛选 · 周期账单 · 桌面小组件 · 导入支付宝 / 微信账单 · WebDAV（坚果云）同步 · 标签 / 多账本 · 借入借出与报销 · 多币种 · 账单起始日

## 许可证

[MIT](LICENSE)
