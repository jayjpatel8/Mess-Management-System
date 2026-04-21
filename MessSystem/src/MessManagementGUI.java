import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.io.FileWriter;
import java.sql.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

class Student {
    private int id;
    private String name;
    private String roomNumber;
    private double balance;

    public Student(int id, String name, String roomNumber, double balance) {
        this.id = id;
        this.name = name;
        this.roomNumber = roomNumber;
        this.balance = balance;
    }
    public int getId() { return id; }
    public String getName() { return name; }
    public String getRoomNumber() { return roomNumber; }
    public double getBalance() { return balance; }
}

class DatabaseManager {
    private static final String URL = "jdbc:oracle:thin:@localhost:1521:dblaB";
    private static final String USER = "mess_admin";
    private static final String PASSWORD = "password123";

    public static Connection getConnection() throws SQLException {
        try { Class.forName("oracle.jdbc.OracleDriver"); }
        catch (ClassNotFoundException e) { System.out.println("Driver missing!"); }
        return DriverManager.getConnection(URL, USER, PASSWORD);
    }

    public static void fixDatabasePasswords() {
        String updateQuery = "UPDATE students SET student_password = 'pass123' WHERE student_password IS NULL";
        try (Connection conn = getConnection(); Statement stmt = conn.createStatement()) {
            stmt.executeUpdate(updateQuery);
            conn.commit();
        } catch (SQLException e) { }
    }

    public static Student authenticateStudent(int id, String password) {
        String query = "SELECT * FROM students WHERE student_id = ? AND TRIM(student_password) = ?";
        try (Connection conn = getConnection(); PreparedStatement pstmt = conn.prepareStatement(query)) {
            pstmt.setInt(1, id);
            pstmt.setString(2, password.trim());
            ResultSet rs = pstmt.executeQuery();
            if (rs.next()) {
                return new Student(rs.getInt("student_id"), rs.getString("name"), rs.getString("room_number"), rs.getDouble("account_balance"));
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return null;
    }

    public static boolean updateStudentPassword(int id, String oldPass, String newPass) {
        String query = "UPDATE students SET student_password = ? WHERE student_id = ? AND TRIM(student_password) = ?";
        try (Connection conn = getConnection(); PreparedStatement pstmt = conn.prepareStatement(query)) {
            pstmt.setString(1, newPass.trim());
            pstmt.setInt(2, id);
            pstmt.setString(3, oldPass.trim());
            int rows = pstmt.executeUpdate();
            if (rows > 0) { conn.commit(); return true; }
        } catch (SQLException e) { e.printStackTrace(); }
        return false;
    }

    public static void addStudent(String name, String room, String pass) {
        String query = "INSERT INTO students (student_id, name, room_number, student_password) VALUES (student_seq.NEXTVAL, ?, ?, ?)";
        try (Connection conn = getConnection(); PreparedStatement pstmt = conn.prepareStatement(query)) {
            pstmt.setString(1, name);
            pstmt.setString(2, room);
            pstmt.setString(3, pass.trim());
            pstmt.executeUpdate();
            conn.commit();
            JOptionPane.showMessageDialog(null, "Student Registered!");
        } catch (SQLException e) { e.printStackTrace(); }
    }

    public static void logMeal(int studentId, String type, double cost) {
        String mealQ = "INSERT INTO meals (meal_id, student_id, meal_type, meal_date, cost) VALUES (meal_seq.NEXTVAL, ?, ?, ?, ?)";
        String balQ = "UPDATE students SET account_balance = account_balance - ? WHERE student_id = ?";
        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try (PreparedStatement ps1 = conn.prepareStatement(mealQ); PreparedStatement ps2 = conn.prepareStatement(balQ)) {
                ps1.setInt(1, studentId); ps1.setString(2, type); ps1.setDate(3, Date.valueOf(LocalDate.now())); ps1.setDouble(4, cost);
                ps1.executeUpdate();
                ps2.setDouble(1, cost); ps2.setInt(2, studentId);
                ps2.executeUpdate();
                conn.commit();
                JOptionPane.showMessageDialog(null, type + " Booked!");
            } catch (SQLException ex) { conn.rollback(); throw ex; }
        } catch (SQLException e) { e.printStackTrace(); }
    }

    public static List<Student> getAllStudents() {
        List<Student> list = new ArrayList<>();
        try (Connection conn = getConnection(); Statement s = conn.createStatement(); ResultSet rs = s.executeQuery("SELECT * FROM students ORDER BY student_id")) {
            while (rs.next()) list.add(new Student(rs.getInt("student_id"), rs.getString("name"), rs.getString("room_number"), rs.getDouble("account_balance")));
        } catch (SQLException e) {}
        return list;
    }

    public static List<String[]> getHistory(int id) {
        List<String[]> list = new ArrayList<>();
        String q = "SELECT meal_type, meal_date, cost FROM meals WHERE student_id = ? ORDER BY meal_date DESC";
        try (Connection conn = getConnection(); PreparedStatement p = conn.prepareStatement(q)) {
            p.setInt(1, id);
            ResultSet rs = p.executeQuery();
            while (rs.next()) list.add(new String[]{rs.getString(1), rs.getDate(2).toString(), rs.getString(3)});
        } catch (SQLException e) {}
        return list;
    }

    public static String[] getStats() {
        String[] s = {"0", "0.00", "0"};
        try (Connection conn = getConnection(); Statement st = conn.createStatement()) {
            ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM students"); if (rs.next()) s[0] = rs.getString(1);
            rs = st.executeQuery("SELECT SUM(ABS(account_balance)) FROM students WHERE account_balance < 0"); if (rs.next() && rs.getString(1) != null) s[1] = rs.getString(1);
            rs = st.executeQuery("SELECT COUNT(*) FROM meals WHERE TRUNC(meal_date) = TRUNC(SYSDATE)"); if (rs.next()) s[2] = rs.getString(1);
        } catch (SQLException e) {}
        return s;
    }

    public static List<String[]> getTodaysBookings() {
        List<String[]> list = new ArrayList<>();
        String q = "SELECT s.name, m.meal_type, m.cost FROM meals m " +
                "JOIN students s ON m.student_id = s.student_id " +
                "WHERE TRUNC(m.meal_date) = TRUNC(SYSDATE) " +
                "ORDER BY m.meal_id DESC";
        try (Connection conn = getConnection(); PreparedStatement p = conn.prepareStatement(q)) {
            ResultSet rs = p.executeQuery();
            while (rs.next()) list.add(new String[]{rs.getString(1), rs.getString(2), "₹ " + rs.getString(3)});
        } catch (SQLException e) { e.printStackTrace(); }
        return list;
    }

    public static Student getById(int id) {
        try (Connection conn = getConnection(); Statement st = conn.createStatement(); ResultSet rs = st.executeQuery("SELECT * FROM students WHERE student_id = " + id)) {
            if (rs.next()) return new Student(rs.getInt(1), rs.getString(2), rs.getString(3), rs.getDouble(4));
        } catch (SQLException e) {}
        return null;
    }
}

class LoginScreen extends JFrame {
    public LoginScreen() {
        setTitle("NIT Rourkela Mess Login");
        setSize(350, 250);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);
        setLayout(new GridLayout(4, 1, 10, 10));

        JComboBox<String> roleBox = new JComboBox<>(new String[]{"Student", "Admin"});
        JTextField userField = new JTextField(15);
        JPasswordField passField = new JPasswordField(15);
        JButton loginBtn = new JButton("Login");

        add(new JPanel(){{ add(new JLabel("Role:")); add(roleBox); }});
        add(new JPanel(){{ add(new JLabel("ID/User:")); add(userField); }});
        add(new JPanel(){{ add(new JLabel("Pass:")); add(passField); }});
        add(loginBtn);

        loginBtn.addActionListener(e -> {
            String role = (String) roleBox.getSelectedItem();
            String user = userField.getText().trim();
            String pass = new String(passField.getPassword()).trim();

            if (role.equals("Admin")) {
                if (user.equals("admin") && pass.equals("admin123")) { dispose(); new AdminDashboard().setVisible(true); }
                else { JOptionPane.showMessageDialog(this, "Wrong Admin Creds!"); }
            } else {
                try {
                    Student s = DatabaseManager.authenticateStudent(Integer.parseInt(user), pass);
                    if (s != null) { dispose(); new StudentDashboard(s).setVisible(true); }
                    else { JOptionPane.showMessageDialog(this, "Invalid Student ID or Password!"); }
                } catch (Exception ex) { JOptionPane.showMessageDialog(this, "ID must be a number!"); }
            }
        });
    }
}

class StudentDashboard extends JFrame {
    private Student student;
    private JLabel balLbl;

    public StudentDashboard(Student s) {
        this.student = s;
        setTitle("Student Portal: " + s.getName());
        setSize(550, 450);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);

        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("Book Meal", createBookPanel());
        tabs.addTab("Daily Menu", createMenuPanel());
        tabs.addTab("History", createHistPanel());
        tabs.addTab("Settings", createSetPanel());
        add(tabs);
    }

    private JPanel createMenuPanel() {
        JPanel p = new JPanel(new BorderLayout());
        p.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));
        String day = LocalDate.now().getDayOfWeek().toString();
        JLabel title = new JLabel("Menu for " + day, JLabel.CENTER);
        title.setFont(new Font("Arial", Font.BOLD, 18));
        p.add(title, BorderLayout.NORTH);

        String[] menuItems = getHardcodedMenu(day);
        String[][] data = {{"Breakfast", menuItems[0]}, {"Lunch", menuItems[1]}, {"Dinner", menuItems[2]}};
        JTable table = new JTable(new DefaultTableModel(data, new String[]{"Meal Type", "Description"}));
        table.setRowHeight(40); table.setEnabled(false);
        p.add(new JScrollPane(table), BorderLayout.CENTER);
        return p;
    }

    private String[] getHardcodedMenu(String day) {
        switch (day) {
            case "MONDAY":    return new String[]{"Idli, Sambar, Tea", "Rice, Dal, Paneer Butter Masala", "Roti, Mix Veg, Egg Curry"};
            case "TUESDAY":   return new String[]{"Puri Sabzi, Coffee", "Veg Biryani, Raita, Papad", "Roti, Tadka Dal, Chicken Curry"};
            case "WEDNESDAY": return new String[]{"Bread-Omelette, Milk", "Jeera Rice, Rajma, Bhindi Fry", "Roti, Dal Fry, Fish Curry/Paneer"};
            case "THURSDAY":  return new String[]{"Poha, Jalebi, Tea", "Rice, Sambar, Aloo Posto", "Roti, Dal, Chana Masala"};
            case "FRIDAY":    return new String[]{"Upma, Chutney, Coffee", "Veg Fried Rice, Manchurian", "Roti, Dal, Chicken Roast/Mushroom"};
            case "SATURDAY":  return new String[]{"Stuffed Paratha, Curd", "Lemon Rice, Curd Rice", "Veg Pulao, Paneer Masala"};
            case "SUNDAY":    return new String[]{"Dosa, Coconut Chutney", "Special Thali, Ice Cream", "Roti, Dal, Veg Kofta"};
            default:          return new String[]{"Not Available", "Not Available", "Not Available"};
        }
    }

    private JPanel createBookPanel() {
        JPanel p = new JPanel(new GridLayout(6, 1, 10, 10));
        p.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));
        balLbl = new JLabel("Dues: ₹ " + Math.abs(student.getBalance()));
        JComboBox<String> mBox = new JComboBox<>(new String[]{"Breakfast", "Lunch", "Dinner"});
        JLabel prcLbl = new JLabel("Price: ₹ 30.00");
        mBox.addActionListener(e -> prcLbl.setText(mBox.getSelectedItem().equals("Breakfast") ? "Price: ₹ 30.00" : "Price: ₹ 50.00"));
        JButton bBtn = new JButton("Book Now");
        bBtn.addActionListener(e -> {
            double cost = mBox.getSelectedItem().equals("Breakfast") ? 30 : 50;
            DatabaseManager.logMeal(student.getId(), (String) mBox.getSelectedItem(), cost);
            student = DatabaseManager.getById(student.getId());
            balLbl.setText("Dues: ₹ " + Math.abs(student.getBalance()));
        });
        JButton logoutBtn = new JButton("Logout");
        logoutBtn.addActionListener(e -> { dispose(); new LoginScreen().setVisible(true); });
        p.add(new JLabel("Welcome " + student.getName())); p.add(balLbl); p.add(mBox); p.add(prcLbl); p.add(bBtn); p.add(logoutBtn);
        return p;
    }

    private JPanel createHistPanel() {
        JPanel p = new JPanel(new BorderLayout());
        DefaultTableModel m = new DefaultTableModel(new String[]{"Meal", "Date", "Cost"}, 0);
        JTable t = new JTable(m);
        JButton r = new JButton("Refresh");
        r.addActionListener(e -> { m.setRowCount(0); for (String[] row : DatabaseManager.getHistory(student.getId())) m.addRow(row); });
        p.add(new JScrollPane(t)); p.add(r, BorderLayout.SOUTH);
        r.doClick();
        return p;
    }

    private JPanel createSetPanel() {
        JPanel p = new JPanel(new GridLayout(4, 2, 5, 5));
        p.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));
        JPasswordField o = new JPasswordField(), n = new JPasswordField(), c = new JPasswordField();
        JButton b = new JButton("Change Password");
        b.addActionListener(e -> {
            String oldP = new String(o.getPassword()).trim(), newP = new String(n.getPassword()).trim(), conP = new String(c.getPassword()).trim();
            if (newP.equals(conP)) {
                if (DatabaseManager.updateStudentPassword(student.getId(), oldP, newP)) {
                    JOptionPane.showMessageDialog(this, "Password Changed!");
                    o.setText(""); n.setText(""); c.setText("");
                } else JOptionPane.showMessageDialog(this, "Incorrect Current Password!");
            } else JOptionPane.showMessageDialog(this, "Mismatch!");
        });
        p.add(new JLabel("Old Password:")); p.add(o); p.add(new JLabel("New Password:")); p.add(n); p.add(new JLabel("Confirm:")); p.add(c); p.add(new JLabel()); p.add(b);
        return p;
    }
}

class AdminDashboard extends JFrame {
    public AdminDashboard() {
        setTitle("Admin Portal");
        setSize(650, 450);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("Stats", createStatsP());
        tabs.addTab("Register", createRegP());
        tabs.addTab("Bills", createBillP());
        tabs.addTab("Today's Bookings", createMealLogP());
        add(tabs);
    }

    private JPanel createStatsP() {
        JPanel p = new JPanel(new GridLayout(5, 1));
        p.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));
        JLabel l1 = new JLabel(), l2 = new JLabel(), l3 = new JLabel();
        JButton r = new JButton("Refresh Stats");
        r.addActionListener(e -> { String[] s = DatabaseManager.getStats(); l1.setText("Students Registered: "+s[0]); l2.setText("Total Mess Dues: ₹"+s[1]); l3.setText("Meals Today: "+s[2]); });
        JButton logoutBtn = new JButton("Logout");
        logoutBtn.addActionListener(e -> { dispose(); new LoginScreen().setVisible(true); });
        p.add(l1); p.add(l2); p.add(l3); p.add(r); p.add(logoutBtn);
        r.doClick();
        return p;
    }

    private JPanel createMealLogP() {
        JPanel p = new JPanel(new BorderLayout());
        p.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        DefaultTableModel m = new DefaultTableModel(new String[]{"Student Name", "Meal Type", "Cost"}, 0);
        JTable t = new JTable(m);
        JButton r = new JButton("Refresh Bookings");
        r.addActionListener(e -> {
            m.setRowCount(0);
            for (String[] row : DatabaseManager.getTodaysBookings()) m.addRow(row);
        });
        p.add(new JLabel("Live Meal Bookings (Today)", JLabel.CENTER), BorderLayout.NORTH);
        p.add(new JScrollPane(t), BorderLayout.CENTER);
        p.add(r, BorderLayout.SOUTH);
        r.doClick();
        return p;
    }

    private JPanel createRegP() {
        JPanel p = new JPanel(new GridLayout(4, 2, 10, 10));
        p.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));
        JTextField n = new JTextField(), r = new JTextField(), ps = new JTextField();
        JButton b = new JButton("Add Student");
        b.addActionListener(e -> { DatabaseManager.addStudent(n.getText(), r.getText(), ps.getText()); n.setText(""); r.setText(""); ps.setText(""); });
        p.add(new JLabel("Name:")); p.add(n); p.add(new JLabel("Room:")); p.add(r); p.add(new JLabel("Set Password:")); p.add(ps); p.add(new JLabel()); p.add(b);
        return p;
    }

    private JPanel createBillP() {
        JPanel p = new JPanel(new BorderLayout());
        DefaultTableModel m = new DefaultTableModel(new String[]{"ID", "Name", "Room", "Dues"}, 0);
        JTable t = new JTable(m);
        JButton r = new JButton("Refresh"), g = new JButton("Gen Bill");
        r.addActionListener(e -> { m.setRowCount(0); for (Student s : DatabaseManager.getAllStudents()) m.addRow(new Object[]{s.getId(), s.getName(), s.getRoomNumber(), Math.abs(s.getBalance())}); });
        g.addActionListener(e -> {
            int row = t.getSelectedRow();
            if (row != -1) {
                Student s = DatabaseManager.getById((int)m.getValueAt(row, 0));
                try (FileWriter fw = new FileWriter(System.getProperty("user.home")+"/Desktop/Bill_"+s.getId()+".txt")) {
                    fw.write("NIT Rourkela Mess Bill\nID: "+s.getId()+"\nName: "+s.getName()+"\nDues: ₹"+Math.abs(s.getBalance()));
                    JOptionPane.showMessageDialog(this, "Bill saved to Desktop");
                } catch (Exception ex) {}
            }
        });
        JPanel bp = new JPanel(); bp.add(r); bp.add(g); p.add(new JScrollPane(t)); p.add(bp, BorderLayout.SOUTH);
        r.doClick();
        return p;
    }
}

public class MessManagementGUI {
    public static void main(String[] args) {
        DatabaseManager.fixDatabasePasswords();
        SwingUtilities.invokeLater(() -> new LoginScreen().setVisible(true));
    }
}