"""Prints 1 when a text field gets the keyboard focus on this desktop, 0 when something else does (AT-SPI).

Switches the session's accessibility flag on while it runs, because browsers and some toolkits only report focus then,
and puts it back. Leaves when its standard input closes.
"""
import os
import signal
import sys
import threading

import gi

gi.require_version('Atspi', '2.0')
from gi.repository import Atspi, Gio, GLib

bus = Gio.bus_get_sync(Gio.BusType.SESSION)


def status(method, *args):
    return bus.call_sync('org.a11y.Bus', '/org/a11y/bus', 'org.freedesktop.DBus.Properties', method,
                         GLib.Variant('(ss%s)' % ('v' if args else ''), ('org.a11y.Status', 'IsEnabled', *args)),
                         None, Gio.DBusCallFlags.NONE, 2000, None)


was_enabled = status('Get').unpack()[0]
if not was_enabled:
    status('Set', GLib.Variant('b', True))

loop = GLib.MainLoop()
last = None


def on_focus(event):
    global last
    if not event.detail1:
        return
    try:
        source = event.source
        typing = (source.get_state_set().contains(Atspi.StateType.EDITABLE)
                  or source.get_role() == Atspi.Role.TERMINAL)
    except GLib.Error:
        return
    if typing != last:
        last = typing
        print(1 if typing else 0, flush=True)


listener = Atspi.EventListener.new(on_focus)
listener.register('object:state-changed:focused')


def watch_parent():
    sys.stdin.read()
    GLib.idle_add(loop.quit)


threading.Thread(target=watch_parent, daemon=True).start()
GLib.unix_signal_add(GLib.PRIORITY_HIGH, signal.SIGTERM, loop.quit)
try:
    loop.run()
finally:
    if not was_enabled:
        status('Set', GLib.Variant('b', False))
    os._exit(0)
