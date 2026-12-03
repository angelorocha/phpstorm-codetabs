<?php

interface RecordRepository
{
    public function find($id);
}

class RecordService
{
    private $repository;

    public function __construct(RecordRepository $repository)
    {
        $this->repository = $repository;
    }

    public function getRecord($id)
    {
        return $this->repository->find($this->validateId($id));
    }

    protected function validateId($id)
    {
        if (!is_numeric($id)) {
            throw new InvalidArgumentException('Invalid ID');
        }
        return (int) $id;
    }

    private function formatName($value)
    {
        // function ignoredDeclaration() {}
        return trim($value . ' function alsoIgnored() {}');
    }

    public static function version()
    {
        return '1.0';
    }
}

function createService(RecordRepository $repository)
{
    return new RecordService($repository);
}
