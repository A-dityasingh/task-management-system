function showSection(section) {
    document.getElementById("overviewSection").style.display = "none";
    document.getElementById("usersSection").style.display = "none";
    document.getElementById("batchesSection").style.display = "none";

    document.getElementById(section + "Section").style.display = "block";
}

async function loadAdminStats() {
    const res = await fetch("/dashboard");
    const data = await res.json();

    const container = document.getElementById("adminStats");
    container.innerHTML = "";

    for (let key in data) {
        container.innerHTML += `
            <div class="col-md-3">
                <div class="card shadow-sm">
                    <div class="card-body">
                        <h6>${key}</h6>
                        <h3>${data[key]}</h3>
                    </div>
                </div>
            </div>
        `;
    }
}

async function loadUsers() {
    const res = await fetch("/users");
    const users = await res.json();

    const table = document.getElementById("userTable");
    table.innerHTML = "";

    users.forEach(u => {
        table.innerHTML += `
            <tr>
                <td>${u.fullName}</td>
                <td>${u.email}</td>
                <td>${u.role}</td>
            </tr>
        `;
    });
}

async function loadBatches() {
    const res = await fetch("/batches");
    const batches = await res.json();

    const table = document.getElementById("batchTable");
    table.innerHTML = "";

    batches.forEach(b => {
        table.innerHTML += `
            <tr>
                <td>${b.batchName}</td>
                <td>ACTIVE</td>
            </tr>
        `;
    });
}

document.getElementById("userForm").addEventListener("submit", async function(e){
    e.preventDefault();
    const formData = new FormData(this);
    await fetch("/users", { method: "POST", body: formData });
    loadUsers();
    this.reset();
});

document.getElementById("batchForm").addEventListener("submit", async function(e){
    e.preventDefault();
    const formData = new FormData(this);
    await fetch("/batches", { method: "POST", body: formData });
    loadBatches();
    this.reset();
});

loadAdminStats();
loadUsers();
loadBatches();
