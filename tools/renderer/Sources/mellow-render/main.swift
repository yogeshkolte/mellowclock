import FadeKit
import Foundation

// mellow-render --spec spec/fade_spec_v1.json --catalog spec/sound_catalog.json \
//               --out ios/MellowClock/Resources/Sounds/ [--check] [--require-all]
//
// Renders each catalog stem into its iOS alarm file and writes iosSha256 into the catalog.
// --check renders into memory and compares byte for byte with the committed files and
// iosSha256, changing nothing. Stems not added yet are skipped with a note, unless
// --require-all is given.

func arg(_ name: String) -> String? {
    let a = CommandLine.arguments
    guard let i = a.firstIndex(of: name), i + 1 < a.count else { return nil }
    return a[i + 1]
}

func fail(_ msg: String) -> Never {
    FileHandle.standardError.write(Data(("mellow-render: " + msg + "\n").utf8))
    exit(1)
}

let cwd = URL(fileURLWithPath: FileManager.default.currentDirectoryPath)
let specURL = URL(fileURLWithPath: arg("--spec") ?? "spec/fade_spec_v1.json", relativeTo: cwd)
let catalogURL = URL(fileURLWithPath: arg("--catalog") ?? "spec/sound_catalog.json", relativeTo: cwd)
let outDir = URL(fileURLWithPath: arg("--out") ?? "ios/MellowClock/Resources/Sounds", relativeTo: cwd)
// mellow-render stem --in <audio file> --out <stem.wav> [--spec spec/fade_spec_v1.json]
//                    [--built-in-fade [--add-fade-from-db -24 --add-fade-seconds 24]]
// Makes a catalog stem from any audio file (WAV, MP3, M4A...). By default it runs the same steps
// as importing a sound in the app (trim, 29.5 s excerpt, -16 LUFS, loop crossfade). With
// --built-in-fade it keeps the file's own fade-in: the first 29.5 s, -16 LUFS, and a fade to
// silence over the last second (see BuiltInFadeStem); --add-fade-from-db gives a file without a
// fade one.
if CommandLine.arguments.dropFirst().first == "stem" {
    guard let input = arg("--in"), let output = arg("--out") else { fail("stem needs --in <audio file> and --out <stem.wav>") }
    let stemSpec: FadeSpec
    do { stemSpec = try FadeSpec.load(from: specURL) } catch { fail("can't read spec: \(error)") }
    let out = URL(fileURLWithPath: output, relativeTo: cwd)
    do {
        try FileManager.default.createDirectory(at: out.deletingLastPathComponent(), withIntermediateDirectories: true)
        let inURL = URL(fileURLWithPath: input, relativeTo: cwd)
        if CommandLine.arguments.contains("--built-in-fade") {
            try await BuiltInFadeStem.makeStem(from: inURL, to: out, spec: stemSpec,
                                               addFadeFromDb: arg("--add-fade-from-db").flatMap(Double.init),
                                               addFadeSeconds: arg("--add-fade-seconds").flatMap(Double.init) ?? 24)
        } else {
            try await Importer.importFile(at: inURL, to: out, spec: stemSpec, platform: .android)
        }
    } catch { fail("\(input): \(error)") }
    guard let data = try? Data(contentsOf: out) else { fail("can't read \(output)") }
    print("stem  \(output)  \(WavIO.sha256Hex(data))")
    exit(0)
}

let check = CommandLine.arguments.contains("--check")
let requireAll = CommandLine.arguments.contains("--require-all")

let spec: FadeSpec
let entries: [CatalogEntry]
var catalogText: String
do {
    spec = try FadeSpec.load(from: specURL)
    let data = try Data(contentsOf: catalogURL)
    entries = try JSONDecoder().decode([CatalogEntry].self, from: data)
    catalogText = String(decoding: data, as: UTF8.self)
} catch {
    fail("can't read spec or catalog: \(error)")
}

let specDir = catalogURL.deletingLastPathComponent()
var problems: [String] = []
var rendered = 0

for e in entries {
    let stem = specDir.appending(path: e.stemFile)
    guard FileManager.default.fileExists(atPath: stem.path) else {
        let msg = "\(e.id): stem not added yet (\(e.stemFile))"
        if requireAll { problems.append(msg) } else { print("skip  " + msg) }
        continue
    }
    let data: Data
    do { data = try Renderer.render(stem: stem, spec: spec) } catch { problems.append("\(e.id): \(error)"); continue }
    let hash = WavIO.sha256Hex(data)
    let dest = outDir.appending(path: e.iosFile)
    if check {
        let committed = try? Data(contentsOf: dest)
        if committed != data { problems.append("\(e.id): \(e.iosFile) differs from a fresh render") }
        if e.iosSha256 != hash { problems.append("\(e.id): iosSha256 in the catalog is out of date") }
    } else {
        do {
            try FileManager.default.createDirectory(at: outDir, withIntermediateDirectories: true)
            try data.write(to: dest, options: .atomic)
        } catch { problems.append("\(e.id): can't write \(dest.path): \(error)"); continue }
        guard WavIO.verify(url: dest, spec: spec) else { problems.append("\(e.id): verify failed"); continue }
        // Update only this entry's iosSha256 line, keeping the catalog's own formatting.
        let old = "\"iosFile\": \"\(e.iosFile)\",\n    \"iosSha256\": \"\(e.iosSha256)\""
        let new = "\"iosFile\": \"\(e.iosFile)\",\n    \"iosSha256\": \"\(hash)\""
        if catalogText.contains(old) { catalogText = catalogText.replacingOccurrences(of: old, with: new) }
        else { problems.append("\(e.id): couldn't find its iosSha256 line in the catalog") }
    }
    rendered += 1
    print("\(check ? "check" : "wrote") \(e.iosFile)  \(hash.prefix(12))")
}

if !check {
    do { try Data(catalogText.utf8).write(to: catalogURL, options: .atomic) } catch { fail("can't update catalog: \(error)") }
}
if !problems.isEmpty { fail(problems.joined(separator: "\n  ")) }
print("\(rendered) of \(entries.count) sounds \(check ? "match" : "rendered")")
