async function loadTasks() {

    const res = await fetch("/tasks?batchId=1");
    const tasks = await res.json();

    const table = document.getElementById("taskTable");
    table.innerHTML = "";

    tasks.forEach(task => {
        table.innerHTML += `
            <tr>
                <td>${task.title}</td>
                <td>${task.deadline}</td>
            </tr>
        `;
    });
}

loadTasks();
