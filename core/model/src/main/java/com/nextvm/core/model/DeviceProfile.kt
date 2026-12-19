package com.nextvm.core.model

/**
 * Verified device profile for legitimate app compatibility testing
 * and controlled guest-environment configuration.
 *
 * IMPORTANT: SecondSpace never spoofs IMEI, serial numbers, MAC addresses,
 * hardware attestation, payment credentials, or Play Integrity results.
 * Physical host CPU, GPU, kernel, sensors, and supported instruction sets
 * cannot be changed by a virtual profile.
 */
data class DeviceProfile(
    val id: String = "default",
    val name: String = "Default Host Device",
    val brand: String = "google",
    val manufacturer: String = "Google",
    val model: String = "Pixel 9",
    val device: String = "caiman",
    val product: String = "caiman",
    val board: String = "caiman",
    val hardware: String = "caiman",
    val fingerprint: String = "google/caiman/caiman:15/AP4A.250105.002/12701944:user/release-keys",
    val androidVersion: String = "15",
    val sdkInt: Int = 35,
    val buildId: String = "AP4A.250105.002",
    val securityPatch: String = "2025-01-05",
    // Kept empty/deprecated for backward JSON compatibility; never spoofed at runtime.
    val serial: String = "",
    val imei: String = "",
    val macAddress: String = "",
    val screenWidthDp: Int = 412,
    val screenHeightDp: Int = 924,
    val resolutionPx: String = "1080 × 2424",
    val densityDpi: Int = 420,
    val locale: String = "en_US",
    val timezone: String = "UTC",
    val carrierName: String = "",
    val mcc: String = "",
    val mnc: String = "",
    // Verified hardware reference metadata (informational & guest-visible hints)
    val socName: String = "Google Tensor G4",
    val cpuArchitecture: String = "ARMv9-A (64-bit)",
    val cpuCores: String = "8 cores (1+3+4)",
    val supportedAbis: List<String> = listOf("arm64-v8a"),
    val gpuRenderer: String = "Arm Mali-G715 MC7",
    val supportedGraphicsApis: String = "Vulkan 1.3, OpenGL ES 3.2",
    val displayCapabilities: String = "6.3\" OLED, 120Hz, HDR10+",
    val isCustom: Boolean = false,
    val category: String = "Flagship",
    val verifiedSource: String = "Official manufacturer specs / AOSP build descriptors",
    val featureDeclarations: Map<String, String> = emptyMap(),
    val cameraCapabilityProfile: String = ""
)

/**
 * Extensible catalog of verified real-world Android device profiles
 * covering major manufacturers for compatibility testing.
 */
object DeviceProfileCatalog {

    val MANUFACTURERS = listOf(
        "All",
        "Google",
        "Samsung",
        "Motorola",
        "OnePlus",
        "Xiaomi",
        "Redmi",
        "POCO",
        "OPPO",
        "Vivo",
        "Realme"
    )

    val VERIFIED_PRESETS: List<DeviceProfile> = listOf(
        // === GOOGLE PIXEL ===
        DeviceProfile(
            id = "google_pixel_9_pro",
            name = "Pixel 9 Pro",
            manufacturer = "Google",
            brand = "google",
            model = "Pixel 9 Pro",
            device = "caiman",
            product = "caiman",
            board = "caiman",
            hardware = "caiman",
            androidVersion = "15",
            sdkInt = 35,
            buildId = "AP4A.250105.002",
            fingerprint = "google/caiman/caiman:15/AP4A.250105.002/12701944:user/release-keys",
            securityPatch = "2025-01-05",
            screenWidthDp = 412,
            screenHeightDp = 915,
            resolutionPx = "1280 × 2856",
            densityDpi = 480,
            socName = "Google Tensor G4",
            cpuArchitecture = "ARMv9.2-A (64-bit)",
            cpuCores = "8 cores (1×X4 + 3×A720 + 4×A520)",
            supportedAbis = listOf("arm64-v8a"),
            gpuRenderer = "Arm Mali-G715 MC7",
            supportedGraphicsApis = "Vulkan 1.3, OpenGL ES 3.2",
            displayCapabilities = "6.3\" LTPO OLED, 1–120Hz, HDR10+"
        ),
        DeviceProfile(
            id = "google_pixel_9",
            name = "Pixel 9",
            manufacturer = "Google",
            brand = "google",
            model = "Pixel 9",
            device = "tokay",
            product = "tokay",
            board = "tokay",
            hardware = "tokay",
            androidVersion = "15",
            sdkInt = 35,
            buildId = "AP4A.250105.002",
            fingerprint = "google/tokay/tokay:15/AP4A.250105.002/12701944:user/release-keys",
            securityPatch = "2025-01-05",
            screenWidthDp = 412,
            screenHeightDp = 924,
            resolutionPx = "1080 × 2424",
            densityDpi = 420,
            socName = "Google Tensor G4",
            cpuArchitecture = "ARMv9.2-A (64-bit)",
            cpuCores = "8 cores (1×X4 + 3×A720 + 4×A520)",
            supportedAbis = listOf("arm64-v8a"),
            gpuRenderer = "Arm Mali-G715 MC7",
            supportedGraphicsApis = "Vulkan 1.3, OpenGL ES 3.2",
            displayCapabilities = "6.3\" OLED, 60–120Hz, HDR10+"
        ),
        DeviceProfile(
            id = "google_pixel_8_pro",
            name = "Pixel 8 Pro",
            manufacturer = "Google",
            brand = "google",
            model = "Pixel 8 Pro",
            device = "husky",
            product = "husky",
            board = "husky",
            hardware = "husky",
            androidVersion = "14",
            sdkInt = 34,
            buildId = "AP2A.240905.003",
            fingerprint = "google/husky/husky:14/AP2A.240905.003/12231197:user/release-keys",
            securityPatch = "2024-09-05",
            screenWidthDp = 448,
            screenHeightDp = 997,
            resolutionPx = "1344 × 2992",
            densityDpi = 480,
            socName = "Google Tensor G3",
            cpuArchitecture = "ARMv9-A (64-bit)",
            cpuCores = "9 cores (1×X3 + 4×A715 + 4×A510)",
            supportedAbis = listOf("arm64-v8a"),
            gpuRenderer = "Arm Immortalis-G715s MC10",
            supportedGraphicsApis = "Vulkan 1.3, OpenGL ES 3.2",
            displayCapabilities = "6.7\" LTPO OLED, 1–120Hz, HDR10+"
        ),

        // === SAMSUNG ===
        DeviceProfile(
            id = "samsung_s25_ultra",
            name = "Galaxy S25 Ultra",
            manufacturer = "Samsung",
            brand = "samsung",
            model = "SM-S938B",
            device = "pa3q",
            product = "pa3qxxx",
            board = "sun",
            hardware = "qcom",
            androidVersion = "15",
            sdkInt = 35,
            buildId = "AP3A.240905.015.A2",
            fingerprint = "samsung/pa3qxxx/pa3q:15/AP3A.240905.015.A2/S938BXXU1AYB4:user/release-keys",
            securityPatch = "2025-02-01",
            screenWidthDp = 412,
            screenHeightDp = 891,
            resolutionPx = "1440 × 3120",
            densityDpi = 560,
            socName = "Qualcomm Snapdragon 8 Elite for Galaxy",
            cpuArchitecture = "ARMv9.2-A (64-bit)",
            cpuCores = "8 cores (2×Prime + 6×Performance)",
            supportedAbis = listOf("arm64-v8a"),
            gpuRenderer = "Qualcomm Adreno 830",
            supportedGraphicsApis = "Vulkan 1.3, OpenGL ES 3.2",
            displayCapabilities = "6.9\" Dynamic LTPO AMOLED 2X, 1–120Hz, HDR10+",
            verifiedSource = "Public SM-S938B specs (application-visible metadata only; physical host hardware unchanged)",
            featureDeclarations = mapOf(
                "SEC_FLOATING_FEATURE_FRAMEWORK_SUPPORT_ONEUI" to "7.0",
                "SEC_FLOATING_FEATURE_CAMERA_SUPPORT_WIDE_LENS" to "TRUE",
                "SEC_FLOATING_FEATURE_CAMERA_SUPPORT_ULTRA_WIDE" to "TRUE",
                "SEC_FLOATING_FEATURE_CAMERA_SUPPORT_TELE" to "TRUE",
                "SEC_FLOATING_FEATURE_CAMERA_SUPPORT_NIGHT_MODE" to "TRUE",
                "SEC_FLOATING_FEATURE_CAMERA_SUPPORT_PRO_MODE" to "TRUE",
                "SEC_FLOATING_FEATURE_CAMERA_CONFIG_CAMCORDER_MODE" to "host-dynamic"
            ),
            cameraCapabilityProfile = "Dynamic Camera2 bridge (only features exposed by physical host hardware report PASS)"
        ),
        DeviceProfile(
            id = "samsung_s24_ultra",
            name = "Galaxy S24 Ultra",
            manufacturer = "Samsung",
            brand = "samsung",
            model = "SM-S928B",
            device = "e3q",
            product = "e3qxxx",
            board = "pineapple",
            hardware = "qcom",
            androidVersion = "14",
            sdkInt = 34,
            buildId = "UP1A.231005.007",
            fingerprint = "samsung/e3qxxx/e3q:14/UP1A.231005.007/S928BXXS3AXFE:user/release-keys",
            securityPatch = "2024-07-01",
            screenWidthDp = 412,
            screenHeightDp = 891,
            resolutionPx = "1440 × 3120",
            densityDpi = 560,
            socName = "Qualcomm Snapdragon 8 Gen 3 for Galaxy",
            cpuArchitecture = "ARMv9.2-A (64-bit)",
            cpuCores = "8 cores (1×X4 + 3×A720 + 2×A720 + 2×A520)",
            supportedAbis = listOf("arm64-v8a"),
            gpuRenderer = "Qualcomm Adreno 750",
            supportedGraphicsApis = "Vulkan 1.3, OpenGL ES 3.2",
            displayCapabilities = "6.8\" Dynamic AMOLED 2X, 1–120Hz, HDR10+"
        ),
        DeviceProfile(
            id = "samsung_s24",
            name = "Galaxy S24",
            manufacturer = "Samsung",
            brand = "samsung",
            model = "SM-S921B",
            device = "e1s",
            product = "e1sxxx",
            board = "s5e9945",
            hardware = "exynos",
            androidVersion = "14",
            sdkInt = 34,
            buildId = "UP1A.231005.007",
            fingerprint = "samsung/e1sxxx/e1s:14/UP1A.231005.007/S921BXXS3AXFE:user/release-keys",
            securityPatch = "2024-07-01",
            screenWidthDp = 360,
            screenHeightDp = 780,
            resolutionPx = "1080 × 2340",
            densityDpi = 480,
            socName = "Samsung Exynos 2400",
            cpuArchitecture = "ARMv9.2-A (64-bit)",
            cpuCores = "10 cores (1×X4 + 2×A720 + 3×A720 + 4×A520)",
            supportedAbis = listOf("arm64-v8a"),
            gpuRenderer = "Samsung Xclipse 940",
            supportedGraphicsApis = "Vulkan 1.3, OpenGL ES 3.2",
            displayCapabilities = "6.2\" Dynamic AMOLED 2X, 1–120Hz, HDR10+"
        ),
        DeviceProfile(
            id = "samsung_z_fold6",
            name = "Galaxy Z Fold6",
            manufacturer = "Samsung",
            brand = "samsung",
            model = "SM-F956B",
            device = "q6q",
            product = "q6qxxx",
            board = "pineapple",
            hardware = "qcom",
            androidVersion = "14",
            sdkInt = 34,
            buildId = "UP1A.231005.007",
            fingerprint = "samsung/q6qxxx/q6q:14/UP1A.231005.007/F956BXXU1AXG4:user/release-keys",
            securityPatch = "2024-07-01",
            screenWidthDp = 690,
            screenHeightDp = 829,
            resolutionPx = "1856 × 2160",
            densityDpi = 420,
            socName = "Qualcomm Snapdragon 8 Gen 3 for Galaxy",
            cpuArchitecture = "ARMv9.2-A (64-bit)",
            cpuCores = "8 cores (1×X4 + 3×A720 + 2×A720 + 2×A520)",
            supportedAbis = listOf("arm64-v8a"),
            gpuRenderer = "Qualcomm Adreno 750",
            supportedGraphicsApis = "Vulkan 1.3, OpenGL ES 3.2",
            displayCapabilities = "7.6\" Foldable Dynamic AMOLED 2X, 1–120Hz",
            category = "Foldable"
        ),
        DeviceProfile(
            id = "samsung_z_flip6",
            name = "Galaxy Z Flip6",
            manufacturer = "Samsung",
            brand = "samsung",
            model = "SM-F741B",
            device = "b6q",
            product = "b6qxxx",
            board = "pineapple",
            hardware = "qcom",
            androidVersion = "14",
            sdkInt = 34,
            buildId = "UP1A.231005.007",
            fingerprint = "samsung/b6qxxx/b6q:14/UP1A.231005.007/F741BXXU1AXG4:user/release-keys",
            securityPatch = "2024-07-01",
            screenWidthDp = 412,
            screenHeightDp = 1004,
            resolutionPx = "1080 × 2640",
            densityDpi = 420,
            socName = "Qualcomm Snapdragon 8 Gen 3 for Galaxy",
            cpuArchitecture = "ARMv9.2-A (64-bit)",
            cpuCores = "8 cores",
            supportedAbis = listOf("arm64-v8a"),
            gpuRenderer = "Qualcomm Adreno 750",
            supportedGraphicsApis = "Vulkan 1.3, OpenGL ES 3.2",
            displayCapabilities = "6.7\" Foldable Dynamic AMOLED 2X, 1–120Hz",
            category = "Foldable"
        ),

        // === MOTOROLA ===
        DeviceProfile(
            id = "motorola_edge_50_ultra",
            name = "Edge 50 Ultra",
            manufacturer = "Motorola",
            brand = "motorola",
            model = "XT2401-1",
            device = "eqs",
            product = "eqs_g",
            board = "pineapple",
            hardware = "qcom",
            androidVersion = "14",
            sdkInt = 34,
            buildId = "U3UX34.56-75",
            fingerprint = "motorola/eqs_g/eqs:14/U3UX34.56-75/e291d:user/release-keys",
            securityPatch = "2024-06-01",
            screenWidthDp = 412,
            screenHeightDp = 915,
            resolutionPx = "1220 × 2712",
            densityDpi = 480,
            socName = "Qualcomm Snapdragon 8s Gen 3",
            cpuArchitecture = "ARMv9.2-A (64-bit)",
            cpuCores = "8 cores (1×X4 + 4×A720 + 3×A520)",
            supportedAbis = listOf("arm64-v8a"),
            gpuRenderer = "Qualcomm Adreno 735",
            supportedGraphicsApis = "Vulkan 1.3, OpenGL ES 3.2",
            displayCapabilities = "6.7\" pOLED, 144Hz, HDR10+"
        ),
        DeviceProfile(
            id = "motorola_razr_50_ultra",
            name = "Razr 50 Ultra",
            manufacturer = "Motorola",
            brand = "motorola",
            model = "XT2451-3",
            device = "arcfox",
            product = "arcfox_g",
            board = "pineapple",
            hardware = "qcom",
            androidVersion = "14",
            sdkInt = 34,
            buildId = "U3UC34.63-50",
            fingerprint = "motorola/arcfox_g/arcfox:14/U3UC34.63-50/b82f1:user/release-keys",
            securityPatch = "2024-07-01",
            screenWidthDp = 412,
            screenHeightDp = 1004,
            resolutionPx = "1080 × 2640",
            densityDpi = 420,
            socName = "Qualcomm Snapdragon 8s Gen 3",
            cpuArchitecture = "ARMv9.2-A (64-bit)",
            cpuCores = "8 cores (1×X4 + 4×A720 + 3×A520)",
            supportedAbis = listOf("arm64-v8a"),
            gpuRenderer = "Qualcomm Adreno 735",
            supportedGraphicsApis = "Vulkan 1.3, OpenGL ES 3.2",
            displayCapabilities = "6.9\" LTPO pOLED, 165Hz, Dolby Vision",
            category = "Foldable"
        ),

        // === ONEPLUS ===
        DeviceProfile(
            id = "oneplus_12",
            name = "OnePlus 12",
            manufacturer = "OnePlus",
            brand = "OnePlus",
            model = "CPH2581",
            device = "OP5929L1",
            product = "CPH2581",
            board = "pineapple",
            hardware = "qcom",
            androidVersion = "14",
            sdkInt = 34,
            buildId = "UKQ1.230924.001",
            fingerprint = "OnePlus/CPH2581/OP5929L1:14/UKQ1.230924.001/U.R4T3.189c61e-1:user/release-keys",
            securityPatch = "2024-08-05",
            screenWidthDp = 412,
            screenHeightDp = 915,
            resolutionPx = "1440 × 3168",
            densityDpi = 560,
            socName = "Qualcomm Snapdragon 8 Gen 3",
            cpuArchitecture = "ARMv9.2-A (64-bit)",
            cpuCores = "8 cores (1×X4 + 3×A720 + 2×A720 + 2×A520)",
            supportedAbis = listOf("arm64-v8a"),
            gpuRenderer = "Qualcomm Adreno 750",
            supportedGraphicsApis = "Vulkan 1.3, OpenGL ES 3.2",
            displayCapabilities = "6.82\" LTPO AMOLED, 1–120Hz, Dolby Vision"
        ),
        DeviceProfile(
            id = "oneplus_13",
            name = "OnePlus 13",
            manufacturer = "OnePlus",
            brand = "OnePlus",
            model = "CPH2653",
            device = "OP5D0DL1",
            product = "CPH2653",
            board = "sun",
            hardware = "qcom",
            androidVersion = "15",
            sdkInt = 35,
            buildId = "AP3A.240905.015.A2",
            fingerprint = "OnePlus/CPH2653/OP5D0DL1:15/AP3A.240905.015.A2/V.R4T2.189c61e:user/release-keys",
            securityPatch = "2025-01-01",
            screenWidthDp = 412,
            screenHeightDp = 915,
            resolutionPx = "1440 × 3168",
            densityDpi = 560,
            socName = "Qualcomm Snapdragon 8 Elite",
            cpuArchitecture = "ARMv9.2-A Oryon (64-bit)",
            cpuCores = "8 cores (2×Prime + 6×Performance)",
            supportedAbis = listOf("arm64-v8a"),
            gpuRenderer = "Qualcomm Adreno 830",
            supportedGraphicsApis = "Vulkan 1.3, OpenGL ES 3.2",
            displayCapabilities = "6.82\" LTPO AMOLED, 1–120Hz, Dolby Vision"
        ),

        // === XIAOMI ===
        DeviceProfile(
            id = "xiaomi_14_ultra",
            name = "Xiaomi 14 Ultra",
            manufacturer = "Xiaomi",
            brand = "Xiaomi",
            model = "24030PN60G",
            device = "aurora",
            product = "aurora_global",
            board = "pineapple",
            hardware = "qcom",
            androidVersion = "14",
            sdkInt = 34,
            buildId = "UKQ1.231003.002",
            fingerprint = "Xiaomi/aurora_global/aurora:14/UKQ1.231003.002/V816.0.9.0.UNAMIXM:user/release-keys",
            securityPatch = "2024-08-01",
            screenWidthDp = 412,
            screenHeightDp = 915,
            resolutionPx = "1440 × 3200",
            densityDpi = 560,
            socName = "Qualcomm Snapdragon 8 Gen 3",
            cpuArchitecture = "ARMv9.2-A (64-bit)",
            cpuCores = "8 cores (1×X4 + 3×A720 + 2×A720 + 2×A520)",
            supportedAbis = listOf("arm64-v8a"),
            gpuRenderer = "Qualcomm Adreno 750",
            supportedGraphicsApis = "Vulkan 1.3, OpenGL ES 3.2",
            displayCapabilities = "6.73\" LTPO AMOLED, 1–120Hz, Dolby Vision"
        ),

        // === REDMI ===
        DeviceProfile(
            id = "redmi_note_13_pro_plus",
            name = "Redmi Note 13 Pro+",
            manufacturer = "Redmi",
            brand = "Redmi",
            model = "23090RA98G",
            device = "zircon",
            product = "zircon_global",
            board = "zircon",
            hardware = "mt6886",
            androidVersion = "14",
            sdkInt = 34,
            buildId = "UP1A.231005.007",
            fingerprint = "Redmi/zircon_global/zircon:14/UP1A.231005.007/V816.0.5.0.UNOMIXM:user/release-keys",
            securityPatch = "2024-07-01",
            screenWidthDp = 407,
            screenHeightDp = 904,
            resolutionPx = "1220 × 2712",
            densityDpi = 480,
            socName = "MediaTek Dimensity 7200-Ultra",
            cpuArchitecture = "ARMv9-A (64-bit)",
            cpuCores = "8 cores (2×A715 + 6×A510)",
            supportedAbis = listOf("arm64-v8a"),
            gpuRenderer = "Arm Mali-G610 MC4",
            supportedGraphicsApis = "Vulkan 1.3, OpenGL ES 3.2",
            displayCapabilities = "6.67\" AMOLED, 120Hz, Dolby Vision",
            category = "Mid-range"
        ),

        // === POCO ===
        DeviceProfile(
            id = "poco_f6_pro",
            name = "POCO F6 Pro",
            manufacturer = "POCO",
            brand = "POCO",
            model = "23113RKC6G",
            device = "vermeer",
            product = "vermeer_global",
            board = "kalama",
            hardware = "qcom",
            androidVersion = "14",
            sdkInt = 34,
            buildId = "UKQ1.230804.001",
            fingerprint = "POCO/vermeer_global/vermeer:14/UKQ1.230804.001/V816.0.6.0.UNKMIXM:user/release-keys",
            securityPatch = "2024-07-01",
            screenWidthDp = 412,
            screenHeightDp = 915,
            resolutionPx = "1440 × 3200",
            densityDpi = 560,
            socName = "Qualcomm Snapdragon 8 Gen 2",
            cpuArchitecture = "ARMv9-A (64-bit)",
            cpuCores = "8 cores (1×X3 + 2×A715 + 2×A710 + 3×A510)",
            supportedAbis = listOf("arm64-v8a"),
            gpuRenderer = "Qualcomm Adreno 740",
            supportedGraphicsApis = "Vulkan 1.3, OpenGL ES 3.2",
            displayCapabilities = "6.67\" AMOLED, 120Hz, Dolby Vision"
        ),

        // === OPPO ===
        DeviceProfile(
            id = "oppo_find_x7_ultra",
            name = "Find X7 Ultra",
            manufacturer = "OPPO",
            brand = "OPPO",
            model = "PHY110",
            device = "OP5965",
            product = "PHY110",
            board = "pineapple",
            hardware = "qcom",
            androidVersion = "14",
            sdkInt = 34,
            buildId = "UKQ1.230924.001",
            fingerprint = "OPPO/PHY110/OP5965:14/UKQ1.230924.001/U.16a21c3-1:user/release-keys",
            securityPatch = "2024-06-05",
            screenWidthDp = 412,
            screenHeightDp = 915,
            resolutionPx = "1440 × 3168",
            densityDpi = 560,
            socName = "Qualcomm Snapdragon 8 Gen 3",
            cpuArchitecture = "ARMv9.2-A (64-bit)",
            cpuCores = "8 cores (1×X4 + 3×A720 + 2×A720 + 2×A520)",
            supportedAbis = listOf("arm64-v8a"),
            gpuRenderer = "Qualcomm Adreno 750",
            supportedGraphicsApis = "Vulkan 1.3, OpenGL ES 3.2",
            displayCapabilities = "6.82\" LTPO AMOLED, 1–120Hz, Dolby Vision"
        ),

        // === VIVO ===
        DeviceProfile(
            id = "vivo_x100_pro",
            name = "vivo X100 Pro",
            manufacturer = "Vivo",
            brand = "vivo",
            model = "V2309",
            device = "PD2309",
            product = "PD2309",
            board = "mt6989",
            hardware = "mt6989",
            androidVersion = "14",
            sdkInt = 34,
            buildId = "UP1A.231005.007",
            fingerprint = "vivo/PD2309/PD2309:14/UP1A.231005.007/compiler06181234:user/release-keys",
            securityPatch = "2024-06-01",
            screenWidthDp = 420,
            screenHeightDp = 933,
            resolutionPx = "1260 × 2800",
            densityDpi = 480,
            socName = "MediaTek Dimensity 9300",
            cpuArchitecture = "ARMv9.2-A (64-bit)",
            cpuCores = "8 cores (4×X4 + 4×A720)",
            supportedAbis = listOf("arm64-v8a"),
            gpuRenderer = "Arm Immortalis-G720 MC12",
            supportedGraphicsApis = "Vulkan 1.3, OpenGL ES 3.2",
            displayCapabilities = "6.78\" LTPO AMOLED, 1–120Hz, HDR10+"
        ),

        // === REALME ===
        DeviceProfile(
            id = "realme_gt_6",
            name = "Realme GT 6",
            manufacturer = "Realme",
            brand = "realme",
            model = "RMX3851",
            device = "RE5C96L1",
            product = "RMX3851",
            board = "pineapple",
            hardware = "qcom",
            androidVersion = "14",
            sdkInt = 34,
            buildId = "UKQ1.230924.001",
            fingerprint = "realme/RMX3851/RE5C96L1:14/UKQ1.230924.001/U.R4T3.189c61e:user/release-keys",
            securityPatch = "2024-07-05",
            screenWidthDp = 421,
            screenHeightDp = 926,
            resolutionPx = "1264 × 2780",
            densityDpi = 480,
            socName = "Qualcomm Snapdragon 8s Gen 3",
            cpuArchitecture = "ARMv9.2-A (64-bit)",
            cpuCores = "8 cores (1×X4 + 4×A720 + 3×A520)",
            supportedAbis = listOf("arm64-v8a"),
            gpuRenderer = "Qualcomm Adreno 735",
            supportedGraphicsApis = "Vulkan 1.3, OpenGL ES 3.2",
            displayCapabilities = "6.78\" LTPO AMOLED, 1–120Hz, Dolby Vision"
        )
    )

    fun findById(id: String): DeviceProfile? =
        VERIFIED_PRESETS.firstOrNull { it.id == id }

    fun search(query: String, manufacturer: String = "All", extras: List<DeviceProfile> = emptyList()): List<DeviceProfile> {
        val all = extras + VERIFIED_PRESETS
        val q = query.trim().lowercase()
        return all.filter { profile ->
            val matchesMfg = manufacturer == "All" ||
                profile.manufacturer.equals(manufacturer, ignoreCase = true) ||
                profile.brand.equals(manufacturer, ignoreCase = true)
            val matchesQuery = q.isEmpty() ||
                profile.name.lowercase().contains(q) ||
                profile.manufacturer.lowercase().contains(q) ||
                profile.model.lowercase().contains(q) ||
                profile.device.lowercase().contains(q) ||
                profile.socName.lowercase().contains(q) ||
                profile.androidVersion.lowercase().contains(q)
            matchesMfg && matchesQuery
        }
    }
}

/**
 * Network access policy for virtual apps.
 */
enum class NetworkPolicy {
    FULL_ACCESS,
    WIFI_ONLY,
    VPN_ONLY,
    OFFLINE,
    CUSTOM_DNS
}

/**
 * Virtual engine lifecycle status.
 */
enum class EngineStatus {
    NOT_INITIALIZED,
    INITIALIZING,
    READY,
    ERROR
}

/**
 * Result wrapper for ALL virtual engine operations.
 * Use this instead of throwing exceptions.
 */
sealed class VmResult<out T> {
    data class Success<T>(val data: T) : VmResult<T>()
    data class Error(val message: String, val exception: Throwable? = null) : VmResult<Nothing>()
    data object Loading : VmResult<Nothing>()

    val isSuccess: Boolean get() = this is Success
    val isError: Boolean get() = this is Error
    val isLoading: Boolean get() = this is Loading

    fun getOrNull(): T? = when (this) {
        is Success -> data
        else -> null
    }

    fun getOrThrow(): T = when (this) {
        is Success -> data
        is Error -> throw exception ?: RuntimeException(message)
        is Loading -> throw IllegalStateException("Result is still loading")
    }

    inline fun <R> map(transform: (T) -> R): VmResult<R> = when (this) {
        is Success -> Success(transform(data))
        is Error -> this
        is Loading -> this
    }

    inline fun onSuccess(action: (T) -> Unit): VmResult<T> {
        if (this is Success) action(data)
        return this
    }

    inline fun onError(action: (String, Throwable?) -> Unit): VmResult<T> {
        if (this is Error) action(message, exception)
        return this
    }
}
