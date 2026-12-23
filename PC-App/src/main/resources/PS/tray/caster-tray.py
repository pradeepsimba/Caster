"""Caster's Linux top-bar icon: a native app indicator with a menu, like other desktop apps have.

Argument: the folder holding caster-tray.svg. Prints "ready", then "open" or "quit" when a menu entry is chosen.
Exits when its standard input closes, so it never outlives Caster.
"""
import ctypes as c
import os
import sys
import threading

gtk = c.CDLL('libgtk-3.so.0')
gobject = c.CDLL('libgobject-2.0.so.0')
indicators = c.CDLL('libayatana-appindicator3.so.1')

Activate = c.CFUNCTYPE(None, c.c_void_p, c.c_void_p)


def function(lib, name, result, *args):
    f = getattr(lib, name)
    f.restype, f.argtypes = result, list(args)
    return f


pointer, text = c.c_void_p, c.c_char_p
init = function(gtk, 'gtk_init_check', c.c_int, pointer, pointer)
menu_new = function(gtk, 'gtk_menu_new', pointer)
item_new = function(gtk, 'gtk_menu_item_new_with_label', pointer, text)
separator_new = function(gtk, 'gtk_separator_menu_item_new', pointer)
append = function(gtk, 'gtk_menu_shell_append', None, pointer, pointer)
show_all = function(gtk, 'gtk_widget_show_all', None, pointer)
main = function(gtk, 'gtk_main', None)
connect = function(gobject, 'g_signal_connect_data', c.c_ulong, pointer, text, Activate, pointer, pointer, c.c_int)
indicator_new = function(indicators, 'app_indicator_new_with_path', pointer, text, text, c.c_int, text)
set_status = function(indicators, 'app_indicator_set_status', None, pointer, c.c_int)
set_title = function(indicators, 'app_indicator_set_title', None, pointer, text)
set_menu = function(indicators, 'app_indicator_set_menu', None, pointer, pointer)


def say(word):
    print(word, flush=True)


def watch_parent():
    sys.stdin.read()
    os._exit(0)


if not init(None, None):
    sys.exit(1)

menu = menu_new()
callbacks = []  # ctypes callbacks must stay referenced while GTK can call them
for label, word in ((b'Open Caster', 'open'), (None, None), (b'Quit', 'quit')):
    item = item_new(label) if label else separator_new()
    if word:
        callbacks.append(Activate(lambda _item, _data, word=word: say(word)))
        connect(item, b'activate', callbacks[-1], None, None, 0)
    append(menu, item)
show_all(menu)

indicator = indicator_new(b'caster-pc-remote', b'caster-tray', 0, os.fsencode(sys.argv[1]))
set_title(indicator, b'Caster PC Remote')
set_menu(indicator, menu)
set_status(indicator, 1)  # active

threading.Thread(target=watch_parent, daemon=True).start()
say('ready')
main()
