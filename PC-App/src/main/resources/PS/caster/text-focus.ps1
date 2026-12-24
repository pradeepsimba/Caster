# Prints 1 when a text field has the keyboard focus, 0 when something else does (Windows UI Automation).
Add-Type -AssemblyName UIAutomationClient, UIAutomationTypes
$last = $null
while ($true) {
    $typing = $false
    try {
        $type = [System.Windows.Automation.AutomationElement]::FocusedElement.Current.ControlType
        $typing = $type -eq [System.Windows.Automation.ControlType]::Edit
    } catch { }
    if ($typing -ne $last) {
        $last = $typing
        [Console]::Out.WriteLine([int]$typing)
        [Console]::Out.Flush()
    }
    Start-Sleep -Milliseconds 400
}
