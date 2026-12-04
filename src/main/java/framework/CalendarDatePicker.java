package framework;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.TextStyle;
import java.time.temporal.WeekFields;
import java.util.Date;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;

/** Pairs an editable ISO date with a keyboard-accessible day calendar. */
final class CalendarDatePicker extends JPanel {
    private final JSpinner date;
    private final JButton open = new JButton(new CalendarIcon());

    CalendarDatePicker(String accessibleName) {
        super(new BorderLayout(2, 0));
        setOpaque(false);
        date = DateSpinners.create(accessibleName);
        LedgerStyle.pickerButton(open);
        open.getAccessibleContext().setAccessibleName("Open calendar");
        open.setToolTipText("Choose a date from the calendar");
        open.addActionListener(event -> openCalendar());
        add(date, BorderLayout.CENTER);
        add(open, BorderLayout.LINE_END);
    }

    Optional<LocalDate> readDate() {
        return DateSpinners.readDate(date);
    }

    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        date.setEnabled(enabled);
        open.setEnabled(enabled);
    }

    private void openCalendar() {
        JDialog dialog = new JDialog(SwingUtilities.getWindowAncestor(this), "Choose a date",
                Dialog.ModalityType.DOCUMENT_MODAL);
        dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        LocalDate initialDate = readDate().orElseGet(LocalDate::now);
        var calendar = new DayCalendar(initialDate, selected -> {
            date.setValue(Date.from(selected.atStartOfDay(ZoneId.systemDefault()).toInstant()));
            // Update the editor even if the model already held this date and the user edited its text.
            ((JSpinner.DateEditor) date.getEditor()).getTextField().setText(selected.toString());
            dialog.dispose();
        });
        dialog.setContentPane(calendar);
        dialog.getRootPane().registerKeyboardAction(event -> dialog.dispose(),
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
        dialog.pack();
        dialog.setResizable(false);
        dialog.setLocationRelativeTo(this);
        SwingUtilities.invokeLater(() -> calendar.focusDay(initialDate));
        dialog.setVisible(true);
    }

    static final class DayCalendar extends JPanel {
        private final MonthPicker month = new MonthPicker("Calendar");
        private final JPanel days = new JPanel(new GridLayout(7, 7, 2, 2));
        private final LocalDate selected;
        private final Consumer<LocalDate> choose;

        DayCalendar(LocalDate selected, Consumer<LocalDate> choose) {
            super(new BorderLayout(0, 8));
            this.selected = selected;
            this.choose = choose;
            setBackground(LedgerStyle.CANVAS);
            setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
            days.setOpaque(false);
            month.setMonth(YearMonth.from(selected));
            month.addChangeListener(this::renderDays);
            add(month, BorderLayout.NORTH);
            add(days, BorderLayout.CENTER);
            JPanel footer = new JPanel(new FlowLayout(FlowLayout.TRAILING, 0, 0));
            footer.setOpaque(false);
            JButton today = new JButton("Today");
            LedgerStyle.button(today, false);
            today.addActionListener(event -> choose.accept(LocalDate.now()));
            footer.add(today);
            add(footer, BorderLayout.SOUTH);
            renderDays();
        }

        private void renderDays() {
            days.removeAll();
            DayOfWeek firstWeekday = WeekFields.of(Locale.getDefault()).getFirstDayOfWeek();
            for (int column = 0; column < 7; column++) {
                String name = firstWeekday.plus(column).getDisplayName(TextStyle.SHORT, Locale.ENGLISH);
                JLabel weekday = LedgerStyle.label(name, 12, LedgerStyle.MUTED);
                weekday.setHorizontalAlignment(SwingConstants.CENTER);
                days.add(weekday);
            }
            YearMonth shown = month.getMonth();
            int offset = Math.floorMod(shown.atDay(1).getDayOfWeek().getValue() - firstWeekday.getValue(), 7);
            for (int cell = 0; cell < 42; cell++) {
                int day = cell - offset + 1;
                if (day < 1 || day > shown.lengthOfMonth()) {
                    days.add(new JLabel());
                } else {
                    LocalDate value = shown.atDay(day);
                    JButton button = new JButton(Integer.toString(day));
                    boolean isSelected = value.equals(selected);
                    LedgerStyle.button(button, isSelected);
                    button.setPreferredSize(new Dimension(36, 30));
                    button.setBorder(BorderFactory.createEmptyBorder(2, 3, 2, 3));
                    button.getAccessibleContext().setAccessibleName(value.toString());
                    if (isSelected) {
                        button.getAccessibleContext().setAccessibleDescription("Selected date");
                        button.setBorder(BorderFactory.createLineBorder(LedgerStyle.INK));
                    }
                    button.addActionListener(event -> choose.accept(value));
                    bindArrow(button, KeyEvent.VK_LEFT, value, -1);
                    bindArrow(button, KeyEvent.VK_RIGHT, value, 1);
                    bindArrow(button, KeyEvent.VK_UP, value, -7);
                    bindArrow(button, KeyEvent.VK_DOWN, value, 7);
                    days.add(button);
                }
            }
            days.revalidate();
            days.repaint();
        }

        private void bindArrow(JButton button, int key, LocalDate current, int step) {
            KeyStroke stroke = KeyStroke.getKeyStroke(key, 0);
            button.getInputMap().put(stroke, stroke);
            button.getActionMap().put(stroke, new AbstractAction() {
                @Override
                public void actionPerformed(ActionEvent event) {
                    LocalDate target = current.plusDays(step);
                    month.setMonth(YearMonth.from(target));
                    focusDay(target);
                }
            });
        }

        private void focusDay(LocalDate target) {
            for (Component component : days.getComponents()) {
                if (component instanceof JButton day && target.toString().equals(
                        day.getAccessibleContext().getAccessibleName())) {
                    day.requestFocusInWindow();
                    return;
                }
            }
        }
    }

    private static final class CalendarIcon implements Icon {
        public int getIconWidth() { return 16; }
        public int getIconHeight() { return 16; }

        public void paintIcon(Component component, Graphics g, int x, int y) {
            g.setColor(component.isEnabled() ? LedgerStyle.INK : Color.GRAY);
            g.drawRoundRect(x + 1, y + 3, 13, 11, 2, 2);
            g.drawLine(x + 2, y + 6, x + 13, y + 6);
            g.drawLine(x + 5, y + 1, x + 5, y + 4);
            g.drawLine(x + 10, y + 1, x + 10, y + 4);
            g.fillRect(x + 4, y + 8, 2, 2);
            g.fillRect(x + 8, y + 8, 2, 2);
        }
    }
}
