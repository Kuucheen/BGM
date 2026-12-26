import Shared
import WidgetKit

/// Connects the shared code with the widgets on the home screen.
final class WidgetKitWidgets: SystemWidgets {
    let folder: String? = WidgetFolder.url?.path

    func findInstalled(onResult: @escaping ([String]) -> Void) {
        WidgetCenter.shared.getCurrentConfigurations { result in
            let widgets = (try? result.get()) ?? []
            onResult(widgets.map(Self.name))
        }
    }

    func reload() { WidgetCenter.shared.reloadAllTimelines() }

    /// `Inbox`, or `Runs:owner/name` for widgets about one repository
    private static func name(_ widget: WidgetInfo) -> String {
        guard #available(iOS 17, *),
              let repository = widget.widgetConfigurationIntent(of: ChooseRepository.self)?.repository
        else { return widget.kind }
        return "\(widget.kind):\(repository.id)"
    }
}
