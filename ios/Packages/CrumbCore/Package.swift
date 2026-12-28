// swift-tools-version: 5.9
import PackageDescription

let package = Package(
    name: "CrumbCore",
    platforms: [
        .iOS(.v17),
        .macOS(.v14)
    ],
    products: [
        .library(
            name: "CrumbCore",
            targets: ["CrumbCore"]
        )
    ],
    targets: [
        .target(
            name: "CrumbCore",
            dependencies: []
        ),
        .testTarget(
            name: "CrumbCoreTests",
            dependencies: ["CrumbCore"]
        )
    ]
)
