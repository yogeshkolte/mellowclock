// swift-tools-version: 6.0
// FadeKit: the shared fade, import DSP and WAV I/O (used by mellow-render and the iOS app).
// mellow-render: renders spec/stems into the iOS alarm files.
import PackageDescription

let package = Package(
    name: "MellowRenderer",
    platforms: [.macOS(.v15), .iOS("26.1")],
    products: [
        .library(name: "FadeKit", targets: ["FadeKit"]),
        .executable(name: "mellow-render", targets: ["mellow-render"]),
    ],
    targets: [
        .target(name: "FadeKit"),
        .executableTarget(name: "mellow-render", dependencies: ["FadeKit"]),
        .testTarget(name: "FadeKitTests", dependencies: ["FadeKit"]),
    ]
)
