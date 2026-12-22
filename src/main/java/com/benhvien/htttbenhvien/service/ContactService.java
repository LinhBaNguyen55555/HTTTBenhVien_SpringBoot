package com.benhvien.htttbenhvien.service;

import com.benhvien.htttbenhvien.dto.request.ContactRequest;
import com.benhvien.htttbenhvien.dto.request.ContactResolution;
import com.benhvien.htttbenhvien.dto.response.ContactRow;
import com.benhvien.htttbenhvien.dto.response.ContactSummary;
import com.benhvien.htttbenhvien.dto.response.EmployeeOption;
import com.benhvien.htttbenhvien.repository.ContactRepository;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class ContactService {
    private final ContactRepository contacts;

    public boolean submit(ContactRequest request) {
        if (!request.valid()) return false;
        contacts.insert(request);
        return true;
    }

    public ContactSummary list(String search,String status) {
        var rows = contacts.list(search,status);
        long unresolved = rows.stream().filter(c -> c.Status()==null || "ChuaXuLy".equals(c.Status())).count();
        long resolved = rows.stream().filter(c -> "DaXuLy".equals(c.Status())).count();
        return new ContactSummary(rows, unresolved, resolved);
    }

    public ContactRow get(int id) {
        return contacts.find(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    public List<EmployeeOption> employees() { return contacts.employees(); }

    public void resolve(ContactResolution request) {
        if (!Set.of("ChuaXuLy","DangXuLy","DaXuLy").contains(request.status())
                || (request.employee()!=null && !contacts.employeeExists(request.employee())))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        if (contacts.resolve(request)==0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }

    public boolean delete(int id) { return contacts.delete(id); }
}
