const navButtons = document.querySelectorAll(".nav-btn");
const pages = document.querySelectorAll(".page");

let students = [];

const fields = [
    "usn", "name", "department", "semester", "phone",
    "email", "father", "mother", "age", "marks",
    "gender", "address"
];

function showPage(pageName) {
    navButtons.forEach(button => {
        button.classList.toggle("active", button.dataset.page === pageName);
    });

    pages.forEach(page => {
        page.classList.toggle("active", page.id === pageName);
    });

    const headings = {
        dashboard: "Dashboard",
        register: "Register Student",
        records: "Student Records",
        about: "About Project",
        source: "Java Source",
        contact: "Contact"
    };

    document.getElementById("pageHeading").textContent =
        headings[pageName] || "ACADEXA";

    if (pageName === "records") loadStudents();
    if (pageName === "dashboard") loadStudents();
}

navButtons.forEach(button => {
    button.addEventListener("click", () => showPage(button.dataset.page));
});

document.querySelectorAll("[data-go]").forEach(button => {
    button.addEventListener("click", () => showPage(button.dataset.go));
});

function showMessage(message, type) {
    const box = document.getElementById("formMessage");
    box.textContent = message;
    box.className = "message " + type;
}

function getFormData() {
    const student = {};

    fields.forEach(field => {
        student[field] = document.getElementById(field).value.trim();
    });

    return student;
}

function clearForm() {
    document.getElementById("studentForm").reset();
    document.getElementById("originalUsn").value = "";
    document.getElementById("formHeading").textContent = "Register a New Student";
    document.getElementById("saveBtn").textContent = "Save Student";
    document.getElementById("cancelEdit").classList.add("hidden");
}

document.getElementById("studentForm").addEventListener("submit", async event => {
    event.preventDefault();

    const student = getFormData();
    const originalUsn = document.getElementById("originalUsn").value;
    const editing = originalUsn !== "";

    if (!student.usn || !student.name) {
        showMessage("Please enter the USN and student name.", "error");
        return;
    }

    if (student.marks !== "" &&
        (Number(student.marks) < 0 || Number(student.marks) > 100)) {
        showMessage("Marks must be between 0 and 100.", "error");
        return;
    }

    if (student.age !== "" &&
        (Number(student.age) < 1 || Number(student.age) > 100)) {
        showMessage("Please enter a valid age.", "error");
        return;
    }

    if (student.phone !== "" && !/^[0-9+\-\s]{7,15}$/.test(student.phone)) {
        showMessage("Please enter a valid phone number.", "error");
        return;
    }

    if (editing) {
        student.originalUsn = originalUsn;
    }

    const button = document.getElementById("saveBtn");
    button.disabled = true;
    button.textContent = "Saving...";

    try {
        const response = await fetch("/students", {
            method: editing ? "PUT" : "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify(student)
        });

        const result = await response.json();

        if (!response.ok) {
            throw new Error(result.error || "Unable to save student.");
        }

        showMessage(result.message, "success");
        clearForm();
        await loadStudents();
    } catch (error) {
        showMessage(error.message, "error");
    } finally {
        button.disabled = false;
        button.textContent = "Save Student";
    }
});

document.getElementById("resetBtn").addEventListener("click", () => {
    setTimeout(() => {
        document.getElementById("formMessage").textContent = "";
        document.getElementById("originalUsn").value = "";
        document.getElementById("formHeading").textContent = "Register a New Student";
        document.getElementById("saveBtn").textContent = "Save Student";
        document.getElementById("cancelEdit").classList.add("hidden");
    }, 0);
});

document.getElementById("cancelEdit").addEventListener("click", () => {
    clearForm();
    document.getElementById("formMessage").textContent = "";
});

async function loadStudents() {
    try {
        const response = await fetch("/students");

        if (!response.ok) {
            throw new Error("Could not load student records.");
        }

        students = await response.json();

        updateDashboard();
        displayStudents();
    } catch (error) {
        console.error(error);
        document.getElementById("studentRecords").innerHTML =
            `<tr><td colspan="7" class="empty">Unable to connect to Java server.</td></tr>`;
    }
}

function updateDashboard() {
    document.getElementById("totalStudents").textContent = students.length;
    document.getElementById("recordCount").textContent = students.length;

    const recent = [...students].slice(-5).reverse();
    const container = document.getElementById("recentStudents");

    if (recent.length === 0) {
        container.innerHTML = '<p class="empty">No students registered yet.</p>';
        return;
    }

    container.innerHTML = recent.map(student => `
        <div class="recent-item">
            <div>
                <strong>${safe(student.name)}</strong>
                <small>${safe(student.usn)} · ${safe(student.department)}</small>
            </div>
            <small>Semester ${safe(student.semester || "-")}</small>
        </div>
    `).join("");
}

function displayStudents() {
    const search = document.getElementById("searchStudent").value
        .trim().toLowerCase();

    const filtered = students.filter(student =>
        ["name", "usn", "department"].some(field =>
            (student[field] || "").toLowerCase().includes(search)
        )
    );

    document.getElementById("recordTotal").textContent =
        `${filtered.length} record${filtered.length === 1 ? "" : "s"}`;

    const tbody = document.getElementById("studentRecords");

    if (filtered.length === 0) {
        tbody.innerHTML =
            '<tr><td colspan="7" class="empty">No matching student records found.</td></tr>';
        return;
    }

    tbody.innerHTML = filtered.map(student => `
        <tr>
            <td>${safe(student.usn)}</td>
            <td>${safe(student.name)}</td>
            <td>${safe(student.department)}</td>
            <td>${safe(student.semester)}</td>
            <td>${safe(student.phone)}</td>
            <td>${safe(student.marks)}</td>
            <td>
                <button class="action-btn" data-edit="${encodeURIComponent(student.usn)}">Edit</button>
                <button class="action-btn delete" data-delete="${encodeURIComponent(student.usn)}">Delete</button>
            </td>
        </tr>
    `).join("");

    tbody.querySelectorAll("[data-edit]").forEach(button => {
        button.addEventListener("click", () => {
            editStudent(decodeURIComponent(button.dataset.edit));
        });
    });

    tbody.querySelectorAll("[data-delete]").forEach(button => {
        button.addEventListener("click", () => {
            deleteStudent(decodeURIComponent(button.dataset.delete));
        });
    });
}

function safe(value) {
    return String(value ?? "").replace(/[&<>"']/g, character => ({
        "&": "&amp;",
        "<": "&lt;",
        ">": "&gt;",
        '"': "&quot;",
        "'": "&#039;"
    })[character]);
}

function editStudent(usn) {
    const student = students.find(item => item.usn === usn);
    if (!student) return;

    showPage("register");

    fields.forEach(field => {
        document.getElementById(field).value = student[field] || "";
    });

    document.getElementById("originalUsn").value = student.usn;
    document.getElementById("formHeading").textContent = "Edit Student Details";
    document.getElementById("saveBtn").textContent = "Update Student";
    document.getElementById("cancelEdit").classList.remove("hidden");

    showMessage("Editing student: " + student.name, "success");
    window.scrollTo({ top: 0, behavior: "smooth" });
}

async function deleteStudent(usn) {
    const student = students.find(item => item.usn === usn);
    if (!student) return;

    const confirmed = confirm(
        `Are you sure you want to delete ${student.name} (${student.usn})?`
    );

    if (!confirmed) return;

    try {
        const response = await fetch(
            "/students?usn=" + encodeURIComponent(usn),
            { method: "DELETE" }
        );

        const result = await response.json();

        if (!response.ok) {
            throw new Error(result.error || "Unable to delete student.");
        }

        await loadStudents();
        alert(result.message);
    } catch (error) {
        alert(error.message);
    }
}

document.getElementById("searchStudent").addEventListener(
    "input", displayStudents
);

loadStudents();