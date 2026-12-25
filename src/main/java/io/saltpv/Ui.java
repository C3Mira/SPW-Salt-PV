package io.saltpv;
final class Ui { static void run(Runnable r) { if (javax.swing.SwingUtilities.isEventDispatchThread()) r.run(); else javax.swing.SwingUtilities.invokeLater(r); } }
